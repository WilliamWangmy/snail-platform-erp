# -*- coding: utf-8 -*-
"""菜单管理与操作日志功能验收脚本（对齐 IAM 详细设计 §13.9.2）。

覆盖链路：
  1. 三级菜单创建（目录→页面→按钮）与管理端树结构/排序
  2. 重复编码、环引用、子节点删除守卫、未注册权限码 BUTTON 拒绝
  3. 角色-菜单授权：使用专用角色 QA_MENU_TEST，不修改 EMPLOYEE 等共享角色；
     授权后删除按钮被引用守卫拒绝，撤销后按钮可删除、守卫解除
  4. /menus/my：只读校验 EMP1001 菜单树仅下发令牌权限码匹配的叶子
  5. 审计：MENU_CHANGE(平台级)、ROLE_MENU_CHANGE(租户级) 均用本次基线 ID 隔离；
     OPERATION 改密日志按本次唯一测试账号隔离，并校验新旧密码均被掩码
  6. 清理：finally 删除本次创建的菜单、停用测试账号、专用角色恢复基线菜单

前置：platform 服务已启动并已执行 seed_demo_data.py（DEMO 租户、admin/EMP1001 可用）；
      使用固定专用角色 QA_MENU_TEST（API 无角色删除端点，脚本复用并复位其菜单基线）。
用法：python scripts/qa_menu_test.py [base_url]
默认 base_url = http://127.0.0.1:8080
"""
import json
import sys
import time
import urllib.error
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
DEMO_PWD = "Demo@123456!"
STAMP = str(int(time.time() * 1000))
QA_ROLE_CODE = "QA_MENU_TEST"
results = []


def req(method, path, body=None, token=None):
    """发起 HTTP 请求，返回 (http_status, 响应 body)；网络/解析异常返回 (0/HTTP码, None)。"""
    data = json.dumps(body).encode("utf-8") if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            raw = resp.read().decode("utf-8")
            try:
                return resp.status, json.loads(raw) if raw else None
            except ValueError:
                return resp.status, None
    except urllib.error.HTTPError as e:
        try:
            raw = e.read().decode("utf-8")
            return e.code, json.loads(raw) if raw else None
        except Exception:
            return e.code, None
    except Exception:
        return 0, None


def check(name, ok, detail=""):
    """记录并打印一条用例结果。"""
    results.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + ("  | " + str(detail) if detail else ""))


def api_ok(d):
    """判断 ApiResponse 是否业务成功。"""
    return isinstance(d, dict) and d.get("code") == "0"


def items_of(d):
    """取分页结果 items，结构不符返回空列表。"""
    data = (d or {}).get("data") or {}
    items = data.get("items") if isinstance(data, dict) else None
    return items if isinstance(items, list) else []


def walk(nodes, out=None):
    """深度优先展开菜单树。"""
    out = [] if out is None else out
    for n in nodes or []:
        if isinstance(n, dict):
            out.append(n)
            walk(n.get("children") or [], out)
    return out


def find_node(nodes, nid):
    """按 ID 查树节点。"""
    for n in nodes or []:
        if isinstance(n, dict) and n.get("id") == nid:
            return n
        hit = find_node((n or {}).get("children") or [], nid)
        if hit:
            return hit
    return None


def find_code(nodes, code):
    """按编码查树节点。"""
    for n in nodes or []:
        if isinstance(n, dict) and n.get("code") == code:
            return n
        hit = find_code((n or {}).get("children") or [], code)
        if hit:
            return hit
    return None


def login(username, password, tenant_code=None):
    """登录并返回 accessToken；失败返回 None。"""
    body = {"username": username, "password": password}
    if tenant_code:
        body["tenantCode"] = tenant_code
    _, d = req("POST", "/api/v1/iam/auth/login", body)
    if not api_ok(d):
        return None
    return ((d.get("data") or {}).get("accessToken"))


def fetch_role(token, role_id):
    """从角色列表取指定角色，返回 RoleView dict 或 None。"""
    _, d = req("GET", "/api/v1/iam/roles", token=token)
    if not api_ok(d) or not isinstance(d.get("data"), list):
        return None
    return next((r for r in d["data"] if isinstance(r, dict) and r.get("id") == role_id), None)


def put_role_menus(token, role_id, version, menu_ids):
    """全量覆盖角色菜单授权。"""
    return req("PUT", "/api/v1/iam/roles/%s/menus" % role_id,
               {"version": version, "menuIds": menu_ids}, token=token)


def latest_audit_id(token, event_type, scope):
    """取指定事件范围最新审计 ID 作为本次操作基线；失败返回 None。"""
    _, d = req("GET", "/api/v1/iam/audit-logs?eventType=%s&scope=%s&page=1&size=1"
               % (event_type, scope), token=token)
    if not api_ok(d):
        return None
    items = items_of(d)
    if not items:
        return 0
    return int(items[0].get("id") or 0)


def new_audits(token, event_type, scope, after_id):
    """查询 ID 大于基线的新增审计记录；查询失败或基线无效返回 None。"""
    if after_id is None:
        return None
    _, d = req("GET", "/api/v1/iam/audit-logs?eventType=%s&scope=%s&page=1&size=200"
               % (event_type, scope), token=token)
    if not api_ok(d):
        return None
    return [x for x in items_of(d)
            if isinstance(x, dict) and int(x.get("id") or 0) > after_id]


def account_detail(token, account_id):
    """查询账号详情，失败返回 None。"""
    _, d = req("GET", "/api/v1/iam/accounts/%s" % account_id, token=token)
    if not api_ok(d):
        return None
    data = d.get("data")
    return data if isinstance(data, dict) else None


def main():
    admin_token = None
    dir_id = menu_id = btn_id = sub_id = None
    dir_ver = menu_ver = btn_ver = sub_ver = 0
    home_id = None
    role_id = None
    role_dirty = False
    qa_id = None

    try:
        admin_token = login("admin", DEMO_PWD)
        check("0a admin 登录获取管理令牌", bool(admin_token), "登录失败" if not admin_token else "")
        if not admin_token:
            raise RuntimeError("admin 登录失败，无法继续执行会修改数据的用例")

        _, tree = req("GET", "/api/v1/iam/menus/tree", token=admin_token)
        home = find_code((tree or {}).get("data"), "workbench.home") if api_ok(tree) else None
        home_id = home.get("id") if home else None
        menu_audit_base = latest_audit_id(admin_token, "MENU_CHANGE", "platform")
        if menu_audit_base is None:
            check("0b 读取 MENU_CHANGE 审计基线", False, "审计查询失败")
        if home_id is None:
            check("0c 预置首页菜单 workbench.home 存在(角色菜单基线要求非空)", False,
                  "请先执行 seed_demo_data.py")

        # ===== 1. 三级菜单创建与管理树 =====
        suffix = STAMP
        dir_code, menu_code, btn_code = "qa.dir." + suffix, "qa.page." + suffix, "qa.btn." + suffix
        _, d = req("POST", "/api/v1/iam/menus", {
            "code": dir_code, "name": "验收目录", "menuType": "DIRECTORY",
            "path": "/qa-" + suffix, "sortOrder": 99, "visible": True}, token=admin_token)
        dir_data = (d or {}).get("data") or {}
        dir_id, dir_ver = dir_data.get("id"), int(dir_data.get("version") or 0)
        check("1a 创建目录菜单", api_ok(d) and bool(dir_id), "code=%s" % (d or {}).get("code"))
        if dir_id is None:
            raise RuntimeError("创建目录菜单失败，终止后续造数")

        _, d = req("POST", "/api/v1/iam/menus", {
            "code": menu_code, "parentId": dir_id, "name": "验收页面", "menuType": "MENU",
            "path": "/qa-" + suffix + "/page", "component": "qa/page",
            "permissionCode": "hrm:org:view", "sortOrder": 1, "visible": True}, token=admin_token)
        menu_data = (d or {}).get("data") or {}
        menu_id, menu_ver = menu_data.get("id"), int(menu_data.get("version") or 0)
        check("1b 创建页面菜单(绑定已注册权限码)", api_ok(d) and bool(menu_id),
              "code=%s" % (d or {}).get("code"))
        if menu_id is None:
            raise RuntimeError("创建页面菜单失败，终止后续造数")

        _, d = req("POST", "/api/v1/iam/menus", {
            "code": btn_code, "parentId": menu_id, "name": "验收按钮", "menuType": "BUTTON",
            "permissionCode": "hrm:org:create", "sortOrder": 1, "visible": True}, token=admin_token)
        btn_data = (d or {}).get("data") or {}
        btn_id, btn_ver = btn_data.get("id"), int(btn_data.get("version") or 0)
        check("1c 创建按钮菜单", api_ok(d) and bool(btn_id), "code=%s" % (d or {}).get("code"))
        if btn_id is None:
            raise RuntimeError("创建按钮菜单失败，终止后续造数")

        _, d = req("POST", "/api/v1/iam/menus", {
            "code": "qa.dir2." + suffix, "parentId": dir_id, "name": "验收子目录", "menuType": "DIRECTORY",
            "path": "/qa-" + suffix + "/sub", "sortOrder": 2, "visible": True}, token=admin_token)
        sub_data = (d or {}).get("data") or {}
        sub_id, sub_ver = sub_data.get("id"), int(sub_data.get("version") or 0)
        check("1d 创建子目录菜单", api_ok(d) and bool(sub_id), "code=%s" % (d or {}).get("code"))
        if sub_id is None:
            raise RuntimeError("创建子目录菜单失败，终止后续造数")

        _, tree = req("GET", "/api/v1/iam/menus/tree", token=admin_token)
        tree_roots = (tree or {}).get("data")
        dir_node = find_node(tree_roots, dir_id)
        page_node = find_node(tree_roots, menu_id)
        child_ids = [c.get("id") for c in ((dir_node or {}).get("children") or [])]
        page_child_ids = [c.get("id") for c in ((page_node or {}).get("children") or [])]
        check("1e 管理端树结构 目录>页面>按钮 且同级按 sortOrder 升序",
              api_ok(tree) and dir_node is not None and page_node is not None
              and child_ids == [menu_id, sub_id] and page_child_ids == [btn_id],
              "dirChildren=%s pageChildren=%s" % (child_ids, page_child_ids))

        # ===== 2. 守卫与错误码 =====
        _, d = req("POST", "/api/v1/iam/menus", {
            "code": dir_code, "name": "重复编码", "menuType": "DIRECTORY",
            "path": "/dup", "sortOrder": 1, "visible": True}, token=admin_token)
        check("2a 重复编码返回 iam.menu.code-duplicate",
              (d or {}).get("code") == "iam.menu.code-duplicate", "code=%s" % (d or {}).get("code"))

        _, d = req("PATCH", "/api/v1/iam/menus/%s" % dir_id,
                   {"parentId": sub_id, "version": dir_ver}, token=admin_token)
        check("2b 父节点变更为自身子孙返回 iam.menu.cyclic-parent",
              (d or {}).get("code") == "iam.menu.cyclic-parent", "code=%s" % (d or {}).get("code"))

        _, d = req("DELETE", "/api/v1/iam/menus/%s?version=%s" % (dir_id, dir_ver), token=admin_token)
        check("2c 删除有子节点目录返回 iam.menu.has-children",
              (d or {}).get("code") == "iam.menu.has-children", "code=%s" % (d or {}).get("code"))

        _, d = req("POST", "/api/v1/iam/menus", {
            "code": "qa.btn.bad." + suffix, "parentId": menu_id, "name": "未注册权限按钮", "menuType": "BUTTON",
            "permissionCode": "iam:qa:not-registered", "sortOrder": 2, "visible": True}, token=admin_token)
        check("2d BUTTON 绑定未注册权限码被拒",
              (d or {}).get("code") not in (None, "0"), "code=%s" % (d or {}).get("code"))

        # ===== 3. 专用角色-菜单授权（不触碰共享角色） =====
        if home_id is not None:
            _, roles = req("GET", "/api/v1/iam/roles", token=admin_token)
            role = None
            if api_ok(roles) and isinstance(roles.get("data"), list):
                role = next((r for r in roles["data"]
                             if isinstance(r, dict) and r.get("code") == QA_ROLE_CODE), None)
            if role is None:
                _, created_role = req("POST", "/api/v1/iam/roles", {
                    "code": QA_ROLE_CODE, "name": "菜单验收专用角色", "dataScopeDefault": "SELF"}, token=admin_token)
                role = (created_role or {}).get("data") if api_ok(created_role) else None
                check("3a 创建专用测试角色 QA_MENU_TEST",
                      api_ok(created_role) and isinstance(role, dict) and role.get("id") is not None,
                      "code=%s" % (created_role or {}).get("code"))
            else:
                check("3a 复用专用测试角色 QA_MENU_TEST", True, "id=%s" % role.get("id"))

            if isinstance(role, dict) and role.get("id") is not None:
                role_id = role.get("id")
                role_ver = int(role.get("version") or 0)
                # 先把专用角色复位到稳定基线：首页菜单。失败则不做授权测试，避免污染旧状态。
                _, baseline = put_role_menus(admin_token, role_id, role_ver, [home_id])
                baseline_ok = api_ok(baseline)
                check("3b 专用测试角色复位基线菜单(首页)", baseline_ok,
                      "code=%s" % (baseline or {}).get("code"))
                if baseline_ok:
                    fresh = fetch_role(admin_token, role_id) or {}
                    grant_ver = fresh.get("version")
                    if grant_ver is None:
                        grant_ver = role_ver + 1
                    grant_audit_base = latest_audit_id(admin_token, "ROLE_MENU_CHANGE", "tenant")
                    _, granted = put_role_menus(admin_token, role_id, int(grant_ver), [btn_id])
                    grant_ok = api_ok(granted) and granted.get("data") == 1
                    if api_ok(granted):
                        role_dirty = True
                    check("3c 专用角色授予测试按钮菜单", grant_ok,
                          "code=%s count=%s" % ((granted or {}).get("code"), (granted or {}).get("data")))

                    if grant_ok:
                        new_role_audits = new_audits(admin_token, "ROLE_MENU_CHANGE", "tenant", grant_audit_base)
                        matched_role = new_role_audits is not None and any(
                            ('"roleId":%s' % role_id) in str(x.get("detail", ""))
                            for x in new_role_audits)
                        check("3d ROLE_MENU_CHANGE 审计已落库(租户 scope，本次授权)",
                              matched_role, "新增条数=%s" % (len(new_role_audits) if new_role_audits is not None else "查询失败"))

                        _, denied_del = req("DELETE", "/api/v1/iam/menus/%s?version=%s" % (btn_id, btn_ver),
                                            token=admin_token)
                        check("3e 被专用角色引用的按钮删除返回 iam.menu.has-children",
                              (denied_del or {}).get("code") == "iam.menu.has-children",
                              "code=%s" % (denied_del or {}).get("code"))

                        fresh = fetch_role(admin_token, role_id) or {}
                        revoke_ver = fresh.get("version")
                        if revoke_ver is None:
                            check("3f 专用角色撤销测试菜单并恢复基线", False, "无法读取角色最新 version")
                        else:
                            _, revoked = put_role_menus(admin_token, role_id, int(revoke_ver), [home_id])
                            revoke_ok = api_ok(revoked)
                            if revoke_ok:
                                role_dirty = False
                            check("3f 专用角色撤销测试菜单并恢复基线", revoke_ok,
                                  "code=%s" % (revoked or {}).get("code"))
                            if revoke_ok:
                                _, allowed_del = req("DELETE", "/api/v1/iam/menus/%s?version=%s"
                                                     % (btn_id, btn_ver), token=admin_token)
                                check("3g 撤销授权后按钮可正常删除", api_ok(allowed_del),
                                      "code=%s" % (allowed_del or {}).get("code"))
                                if api_ok(allowed_del):
                                    btn_id = None

        # ===== 4. /menus/my 只读权限过滤检查 =====
        tok_emp = login("EMP1001", DEMO_PWD, "DEMO")
        if not tok_emp:
            check("4a EMP1001 /menus/my 仅下发令牌权限匹配的叶子", False, "EMP1001 登录失败")
        else:
            _, me = req("GET", "/api/v1/iam/auth/me", token=tok_emp)
            perms = set((((me or {}).get("data") or {}).get("permissions")) or [])
            _, my = req("GET", "/api/v1/iam/menus/my", token=tok_emp)
            my_nodes = walk((my or {}).get("data")) if api_ok(my) else []
            my_codes = [n.get("code") for n in my_nodes]
            unauthorized = [n.get("code") for n in my_nodes
                            if n.get("menuType") != "DIRECTORY" and n.get("permissionCode") not in perms]
            check("4a EMP1001 /menus/my 仅下发令牌权限匹配的叶子(可见验收页面，不含系统管理菜单)",
                  api_ok(me) and api_ok(my) and not unauthorized
                  and "system.menu" not in my_codes and menu_code in my_codes,
                  "perms=%s codes=%s unauthorized=%s" % (sorted(perms), my_codes, unauthorized))

        # ===== 5. MENU_CHANGE 平台级审计（按本次编码定位） =====
        new_menu_audits = new_audits(admin_token, "MENU_CHANGE", "platform", menu_audit_base)
        matched_menu = new_menu_audits is not None and any(
            dir_code in str(x.get("detail", "")) for x in new_menu_audits)
        check("5a MENU_CHANGE 审计已落库(platform scope，本次编码)",
              matched_menu, "新增条数=%s" % (len(new_menu_audits) if new_menu_audits is not None else "基线或查询失败"))

        # ===== 6. 操作日志切面：改密触发 OPERATION 且密码参数掩码 =====
        qa_user = "qa_menu_" + STAMP
        _, created_acc = req("POST", "/api/v1/iam/accounts", {
            "username": qa_user, "displayName": "菜单操作日志验收账号", "accountType": "INTERNAL"},
            token=admin_token)
        qa_data = (created_acc or {}).get("data") or {}
        qa_id = qa_data.get("id")
        check("6a 创建操作日志验收账号(PENDING_ACTIVATION)",
              api_ok(created_acc) and qa_id is not None and qa_data.get("status") == "PENDING_ACTIVATION",
              "id=%s code=%s" % (qa_id, (created_acc or {}).get("code")))

        if qa_id is not None:
            _, enabled = req("POST", "/api/v1/iam/accounts/%s/enable" % qa_id,
                             {"version": int(qa_data.get("version") or 0)}, token=admin_token)
            check("6b 管理员启用测试账号", api_ok(enabled), "code=%s" % (enabled or {}).get("code"))

            # 管理员重置读取的是凭据 version，新账号初始凭据版本为 1（不是账号 version 0）。
            _, reset = req("POST", "/api/v1/iam/admin/accounts/%s/password/reset" % qa_id,
                           {"version": 1}, token=admin_token)
            temp = (reset or {}).get("data")
            if isinstance(temp, dict):
                temp = temp.get("temporaryPassword")
            check("6c 管理员重置密码返回临时密码(凭据 version=1)",
                  api_ok(reset) and bool(temp), "code=%s" % (reset or {}).get("code"))

            if temp:
                tok_qa = login(qa_user, temp)
                check("6d 临时密码登录成功", bool(tok_qa))
                if tok_qa:
                    new_pwd = "QaMask@" + STAMP + "!"
                    _, changed = req("POST", "/api/v1/iam/account/%s/password/change" % qa_id,
                                     {"oldPassword": temp, "newPassword": new_pwd}, token=tok_qa)
                    check("6e 临时密码改密成功(触发 @OperationLog)", api_ok(changed),
                          "code=%s" % (changed or {}).get("code"))
                    if api_ok(changed):
                        _, logs = req("GET", "/api/v1/iam/audit-logs?eventType=OPERATION&scope=tenant"
                                             "&accountId=%s&page=1&size=200" % qa_id, token=admin_token)
                        op_items = [x for x in items_of(logs) if isinstance(x, dict)
                                    and "password:change" in str(x.get("detail", ""))]
                        detail = str(op_items[0].get("detail", "")) if op_items else ""
                        check("6f OPERATION 审计已落库且新旧密码均被掩码",
                              api_ok(logs) and bool(op_items) and "***" in detail
                              and temp not in detail and new_pwd not in detail,
                              "detail=%s" % detail[:240])

    except Exception as exc:
        check("脚本执行未中断", False, repr(exc))

    finally:
        # 清理顺序：先撤销角色对测试按钮的引用，再按按钮/页面/子目录/目录删除菜单
        if admin_token:
            if role_id is not None and role_dirty and home_id is not None:
                role = fetch_role(admin_token, role_id)
                if role is None:
                    check("清理: 专用测试角色恢复基线菜单", False, "无法读取专用角色")
                else:
                    _, restored = put_role_menus(admin_token, role_id, int(role.get("version") or 0), [home_id])
                    if api_ok(restored):
                        role_dirty = False
                    check("清理: 专用测试角色恢复基线菜单", api_ok(restored),
                          "code=%s" % (restored or {}).get("code"))

            for label, mid, ver in (("按钮", btn_id, btn_ver), ("页面", menu_id, menu_ver),
                                    ("子目录", sub_id, sub_ver), ("目录", dir_id, dir_ver)):
                if mid is None:
                    continue
                _, d = req("DELETE", "/api/v1/iam/menus/%s?version=%s" % (mid, ver), token=admin_token)
                check("清理: 删除%s菜单" % label, api_ok(d), "code=%s" % (d or {}).get("code"))

            if qa_id is not None:
                acc = account_detail(admin_token, qa_id)
                if acc is None:
                    check("清理: 停用操作日志测试账号", False, "无法读取账号详情")
                elif acc.get("status") == "DISABLED":
                    check("清理: 测试账号已处于 DISABLED", True, "id=%s" % qa_id)
                else:
                    _, disabled = req("POST", "/api/v1/iam/accounts/%s/disable" % qa_id,
                                      {"version": int(acc.get("version") or 0)}, token=admin_token)
                    check("清理: 停用操作日志测试账号", api_ok(disabled),
                          "code=%s" % (disabled or {}).get("code"))

    total = len(results)
    passed = sum(1 for _, ok, _ in results if ok)
    print("\n===== 菜单与操作日志验收：%d/%d 通过 =====" % (passed, total))
    for name, ok, detail in results:
        if not ok:
            print("  失败项: " + name + "  | " + str(detail))
    return 0 if total > 0 and passed == total else 1


if __name__ == "__main__":
    sys.exit(main())
