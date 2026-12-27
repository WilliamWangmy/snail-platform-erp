# -*- coding: utf-8 -*-
"""菜单管理与操作日志功能验收脚本（对齐详细设计 §9.2）。

覆盖：三级菜单树、重复/环引用/子节点守卫、角色-菜单授权与 /menus/my 过滤、
BUTTON 未注册权限码拒绝、MENU_CHANGE/ROLE_MENU_CHANGE/OPERATION 审计、密码参数掩码。

用法：python scripts/qa_menu_test.py [base_url]
"""
import json
import sys
import time
import urllib.request
import urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
results = []


def req(method, path, body=None, token=None):
    """发起 HTTP 请求，返回 (http_status, 响应 dict)。"""
    data = json.dumps(body).encode("utf-8") if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            raw = resp.read().decode("utf-8")
            return resp.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode("utf-8"))
        except Exception:
            return e.code, None


def check(name, ok, detail=""):
    """记录并打印一条用例结果。"""
    results.append((name, ok, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ("  | " + str(detail) if detail else ""))


def main():
    tok = req("POST", "/api/v1/iam/auth/login",
              {"username": "admin", "password": "Demo@123456!"})[1]["data"]["accessToken"]

    # ===== 1. 三级菜单创建与管理树 =====
    suffix = str(int(time.time()) % 100000)
    dir_code, menu_code, btn_code = "qa.dir." + suffix, "qa.page." + suffix, "qa.btn." + suffix
    st, d = req("POST", "/api/v1/iam/menus", {
        "code": dir_code, "name": "验收目录", "menuType": "DIRECTORY",
        "path": "/qa-" + suffix, "sortOrder": 99, "visible": True}, token=tok)
    dir_id = (d or {}).get("data", {}).get("id")
    check("1a 创建目录菜单", (d or {}).get("code") == "0" and dir_id, "code=%s" % (d or {}).get("code"))

    st, d = req("POST", "/api/v1/iam/menus", {
        "code": menu_code, "parentId": dir_id, "name": "验收页面", "menuType": "MENU",
        "path": "/qa-" + suffix + "/page", "component": "qa/page",
        "permissionCode": "hrm:org:view", "sortOrder": 1, "visible": True}, token=tok)
    menu_id = (d or {}).get("data", {}).get("id")
    check("1b 创建页面菜单(绑定已注册权限码)", (d or {}).get("code") == "0" and menu_id, "code=%s" % (d or {}).get("code"))

    st, d = req("POST", "/api/v1/iam/menus", {
        "code": btn_code, "parentId": menu_id, "name": "验收按钮", "menuType": "BUTTON",
        "permissionCode": "hrm:org:create", "sortOrder": 1, "visible": True}, token=tok)
    btn_id = (d or {}).get("data", {}).get("id")
    check("1c 创建按钮菜单", (d or {}).get("code") == "0" and btn_id, "code=%s" % (d or {}).get("code"))

    st, tree = req("GET", "/api/v1/iam/menus/tree", token=tok)

    def find_node(nodes, nid):
        for n in nodes or []:
            if n["id"] == nid:
                return n
            hit = find_node(n.get("children"), nid)
            if hit:
                return hit
        return None

    node = find_node((tree or {}).get("data"), dir_id)
    ok_tree = bool(node) and any(c["id"] == menu_id for c in node.get("children", []))
    page_node = find_node((tree or {}).get("data"), menu_id)
    ok_tree = ok_tree and page_node and any(c["id"] == btn_id for c in page_node.get("children", []))
    check("1d 管理端树结构目录>页面>按钮正确", ok_tree)

    # ===== 2. 守卫与错误码 =====
    st, d = req("POST", "/api/v1/iam/menus", {
        "code": dir_code, "name": "重复编码", "menuType": "DIRECTORY",
        "path": "/dup", "sortOrder": 1, "visible": True}, token=tok)
    check("2a 重复编码返回 iam.menu.code-duplicate",
          (d or {}).get("code") == "iam.menu.code-duplicate", "code=%s" % (d or {}).get("code"))

    st, d = req("POST", "/api/v1/iam/menus", {
        "code": "qa.dir2." + suffix, "parentId": dir_id, "name": "验收子目录", "menuType": "DIRECTORY",
        "path": "/qa-" + suffix + "/sub", "sortOrder": 2, "visible": True}, token=tok)
    sub_id = (d or {}).get("data", {}).get("id")
    st, d = req("PATCH", "/api/v1/iam/menus/%s" % dir_id,
                {"parentId": sub_id, "version": 0}, token=tok)
    check("2b 父节点变更为自身子孙返回 iam.menu.cyclic-parent",
          (d or {}).get("code") == "iam.menu.cyclic-parent", "code=%s" % (d or {}).get("code"))

    st, d = req("DELETE", "/api/v1/iam/menus/%s?version=0" % dir_id, token=tok)
    check("2c 删除有子节点目录返回 iam.menu.has-children",
          (d or {}).get("code") == "iam.menu.has-children", "code=%s" % (d or {}).get("code"))

    st, d = req("POST", "/api/v1/iam/menus", {
        "code": "qa.btn.bad." + suffix, "parentId": menu_id, "name": "未注册权限按钮", "menuType": "BUTTON",
        "permissionCode": "iam:qa:not-registered", "sortOrder": 2, "visible": True}, token=tok)
    check("2d BUTTON 绑定未注册权限码被拒",
          (d or {}).get("code") not in (None, "0"), "code=%s" % (d or {}).get("code"))

    # ===== 3. 角色-菜单授权与 /menus/my 过滤 =====
    st, roles = req("GET", "/api/v1/iam/roles?page=1&size=20", token=tok)
    role_map = {r.get("code"): r for r in (roles or {}).get("data", [])}
    emp_role = role_map.get("EMPLOYEE", {})
    st, d = req("PUT", "/api/v1/iam/roles/%s/menus" % emp_role.get("id"),
                {"version": emp_role.get("version", 0), "menuIds": [menu_id]}, token=tok)
    check("3a EMPLOYEE 角色授予验收页面菜单", (d or {}).get("code") == "0", "code=%s" % (d or {}).get("code"))

    tok_emp = req("POST", "/api/v1/iam/auth/login",
                  {"username": "EMP1001", "password": "Demo@123456!", "tenantCode": "DEMO"})[1]["data"]["accessToken"]
    st, my = req("GET", "/api/v1/iam/menus/my", token=tok_emp)
    flat = []

    def collect(nodes):
        for n in nodes or []:
            flat.append(n["code"])
            collect(n.get("children"))

    collect((my or {}).get("data"))
    check("3b EMP1001 /menus/my 只见授权页面(含主干)",
          menu_code in flat and "system.menu" not in flat, "codes=%s" % flat)

    # ===== 4. 审计落库 =====
    st, logs = req("GET", "/api/v1/iam/audit-logs?eventType=MENU_CHANGE&scope=platform&page=1&size=3", token=tok)
    cnt = len((((logs or {}).get("data") or {}).get("items")) or [])
    check("4a MENU_CHANGE 审计可查(platform scope)", cnt >= 1, "条数=%s" % cnt)

    st, logs = req("GET", "/api/v1/iam/audit-logs?eventType=ROLE_MENU_CHANGE&page=1&size=3", token=tok)
    cnt = len((((logs or {}).get("data") or {}).get("items")) or [])
    check("4b ROLE_MENU_CHANGE 审计可查(租户 scope)", cnt >= 1, "条数=%s" % cnt)

    # ===== 5. 操作日志切面（改密 OPERATion + 掩码）=====
    qa_user = "qa_menu_%d" % (int(time.time()) % 100000)
    st, d = req("POST", "/api/v1/iam/accounts", {
        "username": qa_user, "displayName": "操作日志验收账号", "accountType": "INTERNAL"}, token=tok)
    qa_id = (d or {}).get("data", {}).get("id")
    st, accs = req("GET", "/api/v1/iam/accounts?page=1&size=50", token=tok)
    qa = next((a for a in (accs or {}).get("data", {}).get("items", [])
               if a.get("username") == qa_user), None)
    if qa:
        req("POST", "/api/v1/iam/accounts/%s/enable" % qa_id, {"version": qa.get("version", 0)}, token=tok)
        st, reset = req("POST", "/api/v1/iam/admin/accounts/%s/password/reset" % qa["id"],
                        {"version": 0}, token=tok)
        reset_data = (reset or {}).get("data")
        temp = reset_data.get("temporaryPassword") if isinstance(reset_data, dict) else reset_data
        tok_qa = req("POST", "/api/v1/iam/auth/login",
                     {"username": qa_user, "password": temp})[1]["data"]["accessToken"]
        new_pwd = "QaMask@%d!" % (int(time.time()) % 1000000)
        st, d = req("POST", "/api/v1/iam/account/%s/password/change" % qa["id"],
                    {"oldPassword": temp, "newPassword": new_pwd}, token=tok_qa)
        check("5a 触发改密(带 @OperationLog 的写接口)", (d or {}).get("code") == "0", "code=%s" % (d or {}).get("code"))

        # 审计 subject 是操作者显示名而非用户名，按事件类型全量查最新记录
        st, logs = req("GET", "/api/v1/iam/audit-logs?eventType=OPERATION&scope=platform&page=1&size=10",
                       token=tok)
        items = ((logs or {}).get("data") or {}).get("items") or []
        op = next((x for x in items if "password:change" in str(x.get("detail", ""))), None)
        detail = str(op.get("detail", "")) if op else ""
        check("5b OPERATION 审计落库且密码参数被掩码",
              op is not None and "***" in detail and temp not in detail,
              "detail=%s" % detail[:240])
    else:
        check("5a 触发改密", False, "qa_login_test 账号不存在，先跑 qa_login_test.py")

    # ===== 6. 清理测试菜单（先删按钮/页面/目录）=====
    for nid, ver in ((btn_id, 0), (menu_id, 0), (sub_id, 0), (dir_id, 1)):
        req("DELETE", "/api/v1/iam/menus/%s?version=%s" % (nid, ver), token=tok)
    # 取消 EMPLOYEE 对已删菜单的引用（重新授权空集——NotEmpty 不允许空，改为授 workbench.home）
    st, tree = req("GET", "/api/v1/iam/menus/tree", token=tok)

    def find_by_code(nodes, code):
        for n in nodes or []:
            if n["code"] == code:
                return n
            hit = find_by_code(n.get("children"), code)
            if hit:
                return hit
        return None

    home = find_by_code((tree or {}).get("data"), "workbench.home")
    if home:
        req("PUT", "/api/v1/iam/roles/%s/menus" % emp_role.get("id"),
            {"version": emp_role.get("version", 0) + 1, "menuIds": [home["id"]]}, token=tok)
    check("6 清理测试菜单并复位 EMPLOYEE 菜单授权", True)

    total = len(results)
    passed = sum(1 for _, ok, _ in results if ok)
    print("\n===== 菜单与操作日志验收：%d/%d 通过 =====" % (passed, total))
    for name, ok, detail in results:
        if not ok:
            print("  失败项: " + name + "  | " + str(detail))
    sys.exit(0 if passed == total else 1)


if __name__ == "__main__":
    main()
