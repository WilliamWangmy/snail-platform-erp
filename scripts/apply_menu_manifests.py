#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""模块菜单清单通用应用器（方案见 docs/项目建设/模块菜单体系建设方案.md）。

发现各模块 starter 资源目录下的 menu/menu-manifest.yml，经 IAM 管理 API 幂等落库：
  1. 注册清单引用的权限码（已存在跳过）；
  2. 按 code 逐节点创建/比对/更新菜单（父节点按 code 解析，乐观锁更新）；
  3. 可选 --grant 把清单菜单合并授权给指定角色（与角色现有菜单取并集）。

插拔语义：--modules 指定要应用的模块（与 snail.deployment.modules 同源），
未列入的模块其清单不应用；清单文件随模块目录存放，模块拆并时自然跟随。

用法示例：
  python scripts/apply_menu_manifests.py                       # 应用全部发现的清单
  python scripts/apply_menu_manifests.py --modules iam,hrm     # 只应用指定模块
  python scripts/apply_menu_manifests.py --grant PLATFORM_ADMIN
"""
import argparse
import json
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

REPO_ROOT = Path(__file__).resolve().parent.parent
BASE = "http://127.0.0.1:8080"
JWKS = "http://127.0.0.1:18081"
MYSQL_CONTAINER = "docker-compose-mysql-1"
MYSQL_PWD = None

# Runner 自身需要的权限码（引导令牌签发时携带）
RUNNER_PERMS = ",".join([
    "iam:permission:view", "iam:permission:register",
    "iam:menu:view", "iam:menu:create", "iam:menu:update", "iam:menu:delete",
    "iam:role:view", "iam:grant:view", "iam:grant:manage",
])

MENU_LEVELS = 3          # 菜单树最大层级（不含 BUTTON）
VALID_MENU_TYPES = {"DIRECTORY", "MENU", "BUTTON"}


def log(msg):
    print(msg, flush=True)


def fail(msg):
    log("[FAIL] " + msg)
    sys.exit(1)


def call(method, path, body=None, tok=None):
    """调用服务端 API，返回 (http_status, parsed_json)。"""
    url = BASE.rstrip("/") + path
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if tok:
        req.add_header("Authorization", "Bearer " + tok)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode())
        except Exception:
            return e.code, {}


def token(perms):
    """向本地 JWKS 签发服务换取 RS256 测试令牌。"""
    q = urllib.parse.urlencode({"permissions": perms, "uid": 1, "tenant": 1, "legal": 1})
    url = JWKS + "/token?" + q
    with urllib.request.urlopen(url, timeout=10) as resp:
        return resp.read().decode()


def mysql(sql, db):
    """容器内 mysql 查询（仅 --grant 时用于读取角色现有菜单）。"""
    cmd = ["docker", "exec", MYSQL_CONTAINER, "mysql", "-uroot", "-p" + MYSQL_PWD,
           "-N", "-B", "-e", sql, db]
    out = subprocess.run(cmd, capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError("mysql 查询失败: %s" % out.stderr.strip()[:200])
    return out.stdout.strip()


def discover_manifests():
    """扫描仓库内全部模块菜单清单，返回 [(module_id, path)]。"""
    if yaml is None:
        fail("缺少 PyYAML：pip install pyyaml")
    found = []
    for p in sorted(REPO_ROOT.glob("snail-platform-modules/**/src/main/resources/menu/menu-manifest.yml")):
        with open(p, encoding="utf-8") as f:
            doc = yaml.safe_load(f)
        if not doc.get("module"):
            fail("清单缺少 module 字段：%s" % p)
        found.append((doc["module"], p, doc))
    return found


def select_manifests(found, modules_arg):
    """按 --modules 过滤清单；支持完整模块 ID 或模块 ID 关键词（如 iam）。"""
    if not modules_arg:
        return found
    keys = [m.strip() for m in modules_arg.split(",") if m.strip()]
    selected = []
    for module_id, path, doc in found:
        if module_id in keys or any(k and (k == module_id or module_id.endswith(k)) for k in keys):
            selected.append((module_id, path, doc))
    missing = [k for k in keys if not any(
        k == m or m.endswith(k) for m, _, _ in found)]
    if missing:
        fail("未找到模块清单：%s（已发现：%s）" % (missing, [m for m, _, _ in found]))
    return selected


def walk_nodes(node, level, path_codes, errors, codes_seen, manifest_path):
    """递归校验节点结构并展开为 (level, node, parent_code) 列表。"""
    code = node.get("code")
    name = node.get("name")
    menu_type = node.get("menuType", "DIRECTORY")
    node = {**node, "menuType": menu_type}  # 归一化：缺省 DIRECTORY
    where = "%s:%s" % (manifest_path.name, code or name)
    if not code or not name:
        errors.append("%s 缺少 code 或 name" % where)
        return []
    if menu_type not in VALID_MENU_TYPES:
        errors.append("%s 非法 menuType=%s" % (where, menu_type))
        return []
    if code in codes_seen:
        errors.append("%s 菜单编码重复：%s" % (where, code))
        return []
    codes_seen.add(code)
    perm = node.get("permissionCode")
    if menu_type == "DIRECTORY" and perm:
        errors.append("%s 目录不允许绑定权限码" % where)
        return []
    if menu_type in ("MENU", "BUTTON") and not perm:
        errors.append("%s %s 必须绑定权限码" % (where, menu_type))
        return []
    if menu_type == "MENU" and not node.get("path"):
        errors.append("%s 页面菜单缺少 path" % where)
        return []
    if menu_type == "BUTTON" and node.get("path"):
        errors.append("%s 按钮不允许配置 path" % where)
        return []
    children = node.get("children") or []
    buttons = node.get("buttons") or []
    if level >= MENU_LEVELS and children:
        errors.append("%s 超过最大菜单层级 %d" % (where, MENU_LEVELS))
        return []
    result = [(level, node, path_codes[-1] if path_codes else None)]
    for child in children:  # 子菜单继续下钻
        result += walk_nodes(child, level + 1, path_codes + [code], errors,
                             codes_seen, manifest_path)
    for btn in buttons:    # 按钮挂在 MENU 下，不计层级；code 缺省派生为 <父code>:<权限码>
        if menu_type != "MENU":
            errors.append("%s 仅页面菜单可挂按钮" % where)
            continue
        btn = {**btn, "menuType": "BUTTON"}
        if not btn.get("code"):
            # 服务端菜单 code 仅允许字母/数字/点/下划线/横线，权限码冒号转为点号
            btn["code"] = "%s.%s" % (code, btn.get("permissionCode", "").replace(":", "."))
        result += walk_nodes(btn, level + 1, path_codes + [code], errors,
                             codes_seen, manifest_path)
    return result


def validate(doc, manifest_path):
    """校验清单结构，返回线性化的 [(level, node, parent_code)]，失败则终止。"""
    errors = []
    codes_seen = set()
    root = doc.get("root")
    if not root:
        fail("%s 缺少 root 节点" % manifest_path)
    flat = walk_nodes(root, 1, [], errors, codes_seen, manifest_path)
    if errors:
        fail("%s 结构校验失败：\n  - %s" % (manifest_path, "\n  - ".join(errors)))
    return flat


def ensure_permissions(doc, flat, tok):
    """注册清单引用的全部权限码（已存在跳过）。"""
    module = doc["module"]
    wanted = sorted({n["permissionCode"] for _, n, _ in flat if n.get("permissionCode")})
    _, d = call("GET", "/api/v1/iam/permissions", tok=tok)
    existing = {p.get("permissionCode") for p in (d.get("data") or [])}
    created = 0
    for code in wanted:
        if code in existing:
            continue
        s, d = call("POST", "/api/v1/iam/permissions",
                    {"permissionCode": code, "description": "模块菜单清单权限码（%s）" % module}, tok=tok)
        if s not in (200, 201):
            fail("注册权限码失败 %s: HTTP %s %s" % (code, s, json.dumps(d, ensure_ascii=False)[:200]))
        created += 1
        log("  + 权限码注册 %s" % code)
    log("  权限码：共 %d 个，新注册 %d 个" % (len(wanted), created))


def load_menu_index(tok):
    """拉取管理端全量菜单树，展开为 code -> node 映射。"""
    _, d = call("GET", "/api/v1/iam/menus/tree", tok=tok)
    index = {}

    def walk(nodes):
        for n in nodes or []:
            index[n["code"]] = n
            walk(n.get("children"))

    walk(d.get("data") or [])
    return index


def menu_payload(node, parent_code, parent_id):
    """构造创建/比对字段集；BUTTON 无 path/component。"""
    is_button = node.get("menuType") == "BUTTON"
    return {
        "code": node["code"],
        "parentId": parent_id,
        "name": node["name"],
        "menuType": node["menuType"],
        "path": None if is_button else node.get("path"),
        "component": None if is_button else node.get("component"),
        "icon": node.get("icon"),
        "permissionCode": node.get("permissionCode"),
        "sortOrder": int(node.get("sortOrder") or 0),
        "visible": bool(node.get("visible", True)),
        "_parentCode": parent_code,
    }


def apply_menus(doc, flat, tok):
    """按清单逐节点创建/更新菜单，返回 (created, updated, skipped) 计数。"""
    index = load_menu_index(tok)
    created = updated = skipped = 0
    id_by_code = {code: n["id"] for code, n in index.items()}
    for level, node, parent_code in flat:
        payload = menu_payload(node, parent_code,
                               id_by_code.get(parent_code) if parent_code else None)
        if parent_code and payload["parentId"] is None:
            fail("菜单 %s 的父节点 %s 不存在且未被本清单创建" % (node["code"], parent_code))
        existing = index.get(node["code"])
        if existing is None:
            body = {k: v for k, v in payload.items() if not k.startswith("_")}
            if body["parentId"] is None:
                body.pop("parentId")
            s, d = call("POST", "/api/v1/iam/menus", body, tok=tok)
            if s not in (200, 201):
                fail("创建菜单失败 %s: HTTP %s %s" % (node["code"], s, json.dumps(d, ensure_ascii=False)[:200]))
            view = d.get("data") or {}
            id_by_code[node["code"]] = view["id"]
            index[node["code"]] = {**body, "id": view["id"], "version": view.get("version", 0)}
            created += 1
            log("  + 创建菜单 L%d %s（%s）" % (level, node["code"], node["name"]))
            continue
        # 已存在：逐字段比对（父节点按 code 语义比较），有差异才带乐观锁更新
        diff = {}
        if existing["name"] != payload["name"]:
            diff["name"] = payload["name"]
        if existing.get("menuType") != payload["menuType"]:
            diff["menuType"] = payload["menuType"]
        existing_parent = None
        if existing.get("parentId") is not None:
            existing_parent = next((c for c, n in index.items() if n["id"] == existing["parentId"]), None)
        if existing_parent != payload["_parentCode"]:
            diff["parentId"] = payload["parentId"]
        for field in ("path", "component", "icon", "permissionCode"):
            if existing.get(field) != payload[field]:
                diff[field] = payload[field]
        if existing.get("sortOrder") != payload["sortOrder"]:
            diff["sortOrder"] = payload["sortOrder"]
        if bool(existing.get("visible", True)) != payload["visible"]:
            diff["visible"] = payload["visible"]
        if diff:
            diff["version"] = existing.get("version", 0)
            s, d = call("PATCH", "/api/v1/iam/menus/%d" % existing["id"], diff, tok=tok)
            if s not in (200, 201):
                fail("更新菜单失败 %s: HTTP %s %s" % (node["code"], s, json.dumps(d, ensure_ascii=False)[:200]))
            updated += 1
            log("  ~ 更新菜单 %s：%s" % (node["code"], ",".join(sorted(k for k in diff if k != "version"))))
        else:
            skipped += 1
        id_by_code[node["code"]] = existing["id"]
    return created, updated, skipped


def grant_role(role_code, manifest_codes, tok):
    """把清单菜单合并授权给角色（读取角色现有菜单取并集，全量替换提交）。"""
    _, d = call("GET", "/api/v1/iam/roles?page=1&size=100", tok=tok)
    data = d.get("data") or {}
    roles = data.get("items") if isinstance(data, dict) else data
    role = next((r for r in roles or [] if r.get("code") == role_code), None)
    if not role:
        fail("角色不存在：%s" % role_code)
    rid = role["id"]
    want_codes = ",".join("'%s'" % c for c in manifest_codes)
    existing_ids = set()
    try:
        raw = mysql("SELECT menu_id FROM iam_role_menu WHERE role_id=%d" % rid, "snail_platform_iam")
        existing_ids = {int(x) for x in raw.splitlines() if x.strip()}
    except RuntimeError as e:
        fail("--grant 需要访问数据库读取角色现有菜单：%s" % e)
    index = load_menu_index(tok)
    for code in manifest_codes:
        node = index.get(code)
        if node:
            existing_ids.add(node["id"])
    ver = None
    _, d = call("GET", "/api/v1/iam/roles/%d" % rid, tok=tok)
    if d.get("data"):
        ver = d["data"].get("version")
    if ver is None:
        raw = mysql("SELECT version FROM iam_role WHERE id=%d" % rid, "snail_platform_iam")
        ver = int(raw or 0)
    s, d = call("PUT", "/api/v1/iam/roles/%d/menus" % rid,
                {"version": int(ver), "menuIds": sorted(existing_ids)}, tok=tok)
    if s not in (200, 201):
        fail("角色菜单授权失败 %s: HTTP %s %s" % (role_code, s, json.dumps(d, ensure_ascii=False)[:200]))
    log("  授权完成：%s 现有 %d 个菜单" % (role_code, len(existing_ids)))


def main():
    global BASE, JWKS, MYSQL_CONTAINER, MYSQL_PWD
    ap = argparse.ArgumentParser(description="应用模块菜单清单（幂等）")
    ap.add_argument("--base", default=BASE, help="服务地址，默认 http://127.0.0.1:8080")
    ap.add_argument("--jwks", default=JWKS, help="本地 JWKS 签发地址，默认 http://127.0.0.1:18081")
    ap.add_argument("--modules", default=None, help="仅应用指定模块（逗号分隔，如 iam,hrm,common）")
    ap.add_argument("--grant", default=None, metavar="ROLE_CODE", help="将清单菜单合并授权给指定角色")
    ap.add_argument("--mysql-container", default=MYSQL_CONTAINER, help="MySQL 容器名（--grant 时使用）")
    ap.add_argument("--mysql-pwd", default=None, help="MySQL root 密码；缺省从容器环境变量读取")
    args = ap.parse_args()
    BASE = args.base
    JWKS = args.jwks
    MYSQL_CONTAINER = args.mysql_container
    global MYSQL_PWD
    MYSQL_PWD = args.mysql_pwd or subprocess.check_output(
        ["docker", "exec", MYSQL_CONTAINER, "printenv", "MYSQL_ROOT_PASSWORD"], text=True).strip()

    found = discover_manifests()
    if not found:
        fail("未发现任何 menu-manifest.yml")
    log("发现清单：%s" % ", ".join(m for m, _, _ in found))
    selected = select_manifests(found, args.modules)
    log("应用模块：%s" % ", ".join(m for m, _, _ in selected))

    tok = token(RUNNER_PERMS)
    total = {"created": 0, "updated": 0, "skipped": 0}
    all_codes = []
    for module_id, path, doc in selected:
        log("== 模块 %s（%s）" % (module_id, path.relative_to(REPO_ROOT)))
        flat = validate(doc, path)
        ensure_permissions(doc, flat, tok)
        created, updated, skipped = apply_menus(doc, flat, tok)
        total["created"] += created
        total["updated"] += updated
        total["skipped"] += skipped
        all_codes.extend(node["code"] for _, node, _ in flat)
        log("  菜单：创建 %d / 更新 %d / 一致跳过 %d" % (created, updated, skipped))

    if args.grant:
        for module_id, path, doc in selected:
            log("== 角色授权 %s" % module_id)
            flat = validate(doc, path)
            grant_role(args.grant, [node["code"] for _, node, _ in flat], tok)

    log("完成：创建 %d，更新 %d，一致 %d" % (total["created"], total["updated"], total["skipped"]))


if __name__ == "__main__":
    main()
