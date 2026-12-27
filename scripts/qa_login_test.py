# -*- coding: utf-8 -*-
"""账密登录功能验收测试脚本（针对 2026-12-27 登录功能建设，对齐详细设计 §4.2 状态机）。

覆盖链路：
  A. 基础链路：JWKS / 登录模式发现 / 正常登录 / me / 业务接口 / 未认证拒绝
  B. 防枚举：存在账号与不存在账号错误文案一致；待激活账号按设计拒绝(状态机第3步)
  C. 开户激活链路：建号(PENDING_ACTIVATION) → 登录被拒 → enable 激活 → 管理员重置
     → 临时密码登录(强改密受限令牌) → 本人改密 → 新密码正常登录
  D. 锁定链路：连错 5 次锁定 → 管理员解锁 → 恢复登录
  E. 租户策略：关闭本地登录按状态机第1步拒绝(iam.login.method-disabled) /
     login-methods 摘除 PASSWORD 保留 OIDC / 恢复开关
  F. 审计：LOGIN_SUCCESS / LOGIN_FAILURE 落库

用法：python scripts/qa_login_test.py [base_url]
默认 base_url = http://127.0.0.1:8080
"""
import json
import sys
import time
import urllib.request
import urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8080"
DEMO_PWD = "Demo@123456!"
QA_USER = "qa_login_%d" % int(time.time())
QA_NEW_PWD = "QaLogin@2026x!"

results = []


def req(method, path, body=None, token=None):
    """发起 HTTP 请求，返回 (http_status, 响应dict)。网络错误返回 (0, None)。"""
    url = BASE + path
    data = json.dumps(body).encode("utf-8") if body is not None else None
    r = urllib.request.Request(url, data=data, method=method)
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
    except Exception:
        return 0, None


def check(name, ok, detail=""):
    """记录并打印一条用例结果。"""
    results.append((name, ok, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ("  | " + str(detail) if detail else ""))


def login(username, password, tenant_code=None):
    """执行登录并返回 (code, data)。"""
    body = {"username": username, "password": password}
    if tenant_code:
        body["tenantCode"] = tenant_code
    _, d = req("POST", "/api/v1/iam/auth/login", body)
    if d is None:
        return "NETWORK_ERROR", None
    return d.get("code"), d.get("data")


def qa_account(admin_token):
    """取测试账号详情，返回 (id, version, status)。"""
    st, d = req("GET", "/api/v1/iam/accounts?page=1&size=50", token=admin_token)
    items = ((d or {}).get("data") or {}).get("items", [])
    qa = next((a for a in items if a.get("username") == QA_USER), None)
    if not qa:
        return None, None, None
    return qa.get("id"), qa.get("version") or 0, qa.get("status")


def main():
    # ============ A. 基础链路 ============
    st, jwks = req("GET", "/.well-known/jwks")
    kids = [k.get("kid") for k in (jwks or {}).get("keys", [])]
    check("A1 JWKS 端点可用且含 platform kid", st == 200 and any(k and k.startswith("platform-") for k in kids),
          "http=%s kids=%s" % (st, kids))

    _, lm = req("GET", "/api/v1/iam/auth/login-methods")
    methods = (lm or {}).get("data", {}).get("methods", [])
    check("A2 登录模式发现(不带租户)返回空清单(设计:不泄露租户存在性)", (lm or {}).get("code") == "0" and len(methods) == 0,
          "methods=%s" % [m.get("mode") for m in methods])

    _, lm2 = req("GET", "/api/v1/iam/auth/login-methods?tenantCode=DEMO")
    modes2 = [m.get("mode") for m in (lm2 or {}).get("data", {}).get("methods", [])]
    check("A3 登录模式发现(DEMO租户)含 PASSWORD+OIDC", (lm2 or {}).get("code") == "0" and set(modes2) == {"PASSWORD", "OIDC"},
          "modes=%s" % modes2)

    code, data = login("admin", DEMO_PWD)
    admin_token = (data or {}).get("accessToken")
    check("A4 admin 正常登录签发令牌", code == "0" and bool(admin_token)
          and (data or {}).get("mustChangePassword") is False,
          "code=%s mustChange=%s" % (code, (data or {}).get("mustChangePassword")))

    code, data = login("EMP1001", DEMO_PWD, "DEMO")
    check("A5 EMP1001 带 tenantCode 登录成功", code == "0" and bool((data or {}).get("accessToken")), "code=" + code)

    st, me = req("GET", "/api/v1/iam/auth/me", token=admin_token)
    me_id = ((me or {}).get("data") or {}).get("accountId")
    check("A6 平台令牌访问 /auth/me 返回主体", st == 200 and (me or {}).get("code") == "0" and me_id is not None,
          "accountId=%s displayName=%s" % (me_id, ((me or {}).get("data") or {}).get("displayName")))

    st, me_anon = req("GET", "/api/v1/iam/auth/me")
    check("A7 无令牌访问 /auth/me 被拒", st in (401, 403), "http=%s" % st)

    st, tree = req("GET", "/api/v1/hrm/organizations/tree", token=admin_token)
    check("A8 平台令牌访问 HRM 业务接口", st == 200 and (tree or {}).get("code") == "0", "http=%s" % st)
    st, accs = req("GET", "/api/v1/iam/accounts?page=1&size=5", token=admin_token)
    check("A9 平台令牌访问 IAM 账号列表", st == 200 and (accs or {}).get("code") == "0", "http=%s" % st)

    # ============ B. 防枚举与状态机准入 ============
    code_bad, _ = login("admin", "Wrong@Pwd123!")
    code_nouser, _ = login("no_such_user_qa", "Wrong@Pwd123!")
    check("B1 错误密码返回统一码 iam.credential.invalid", code_bad == "iam.credential.invalid", "code=" + code_bad)
    check("B2 不存在账号同样返回 iam.credential.invalid(防枚举)", code_nouser == "iam.credential.invalid",
          "code=" + code_nouser)

    # ============ C. 开户激活链路(设计 §4.2 / §6.1) ============
    st, created = req("POST", "/api/v1/iam/accounts", {
        "username": QA_USER, "displayName": "登录验收测试账号", "accountType": "INTERNAL",
    }, token=admin_token)
    qa_id = ((created or {}).get("data") or {}).get("id")
    check("C1 管理员创建测试账号", (created or {}).get("code") == "0" and qa_id, "id=%s" % qa_id)
    qa_id, qa_ver, qa_status = qa_account(admin_token)
    check("C1b 新账号初始状态为 PENDING_ACTIVATION", qa_status == "PENDING_ACTIVATION", "status=%s" % qa_status)

    # 建号后先归位：临时密码登录应被状态机第3步拒绝(待激活不可登录)
    code, _ = login(QA_USER, QA_NEW_PWD)
    check("C2 PENDING_ACTIVATION 登录被拒(iam.account.pending-activation)",
          code == "iam.account.pending-activation", "code=" + code)

    if qa_status != "ACTIVE":
        st, enabled = req("POST", "/api/v1/iam/accounts/%s/enable" % qa_id, {"version": qa_ver}, token=admin_token)
        check("C3 管理员启用账号激活为 ACTIVE", (enabled or {}).get("code") == "0"
              and ((enabled or {}).get("data") or {}).get("status") == "ACTIVE",
              "code=%s" % (enabled or {}).get("code"))

    qa_id, qa_ver, _ = qa_account(admin_token)
    # reset 的 version 是凭据行(iam_account_credential)乐观锁版本；新账号凭据初始为 0
    st, reset = req("POST", "/api/v1/iam/admin/accounts/%s/password/reset" % qa_id, {"version": 0}, token=admin_token)
    reset_data = (reset or {}).get("data")
    temp_pwd = reset_data.get("temporaryPassword") if isinstance(reset_data, dict) else reset_data
    check("C4 管理员重置密码返回一次性临时密码", (reset or {}).get("code") == "0" and bool(temp_pwd),
          "code=%s" % (reset or {}).get("code"))

    code, data = login(QA_USER, temp_pwd)
    qa_token = (data or {}).get("accessToken")
    check("C5 临时密码登录返回强改密标记 mustChangePassword=true", code == "0" and (data or {}).get("mustChangePassword") is True,
          "code=%s mustChange=%s" % (code, (data or {}).get("mustChangePassword")))

    st, denied = req("GET", "/api/v1/iam/accounts?page=1&size=5", token=qa_token)
    check("C6 强改密受限令牌无权限访问业务接口", st in (401, 403) or (denied or {}).get("code") not in (None, "0"),
          "http=%s code=%s" % (st, (denied or {}).get("code")))

    st, changed = req("POST", "/api/v1/iam/account/%s/password/change" % qa_id,
                      {"oldPassword": temp_pwd, "newPassword": QA_NEW_PWD}, token=qa_token)
    check("C7 受限令牌本人改密成功", (changed or {}).get("code") == "0", "code=%s" % (changed or {}).get("code"))

    _, qa_view = qa_account(admin_token) if False else (0, req("GET", "/api/v1/iam/accounts?page=1&size=50", token=admin_token)[1])
    items = ((qa_view or {}).get("data") or {}).get("items", [])
    qa_now = next((a for a in items if a.get("id") == qa_id), {})
    check("C8 改密后账号保持 ACTIVE(幂等激活)", qa_now.get("status") == "ACTIVE", "status=%s" % qa_now.get("status"))

    code, data = login(QA_USER, QA_NEW_PWD)
    check("C9 新密码登录 mustChangePassword=false", code == "0" and (data or {}).get("mustChangePassword") is False,
          "code=%s" % code)

    code_old, _ = login(QA_USER, temp_pwd)
    check("C10 旧临时密码已失效", code_old == "iam.credential.invalid", "code=" + code_old)

    # ============ D. 锁定链路 ============
    for i in range(5):
        code, _ = login(QA_USER, "Wrong@Pwd123!")
    code_locked, _ = login(QA_USER, QA_NEW_PWD)
    check("D1 连错5次后正确密码也返回 iam.account.locked", code_locked == "iam.account.locked", "code=" + code_locked)

    qa_id, qa_ver, _ = qa_account(admin_token)
    st, unlocked = req("POST", "/api/v1/iam/accounts/%s/unlock" % qa_id, {"version": qa_ver}, token=admin_token)
    check("D2 管理员解锁成功", (unlocked or {}).get("code") == "0", "code=%s" % (unlocked or {}).get("code"))

    code, _ = login(QA_USER, QA_NEW_PWD)
    check("D3 解锁后登录恢复", code == "0", "code=" + code)

    # ============ E. 租户策略开关 ============
    st, pol = req("GET", "/api/v1/iam/tenants/1/login-policy", token=admin_token)
    check("E1 查询租户登录策略", (pol or {}).get("code") == "0", pol)

    st, off = req("PATCH", "/api/v1/iam/tenants/1/login-policy",
                  {"localLoginEnabled": False}, token=admin_token)
    check("E2 关闭本地登录开关", (off or {}).get("code") == "0", "code=%s" % (off or {}).get("code"))

    code_off, _ = login("EMP1002", DEMO_PWD)
    check("E3 关闭后登录返回 iam.login.method-disabled(状态机第1步)", code_off == "iam.login.method-disabled",
          "code=" + code_off)

    _, lm_off = req("GET", "/api/v1/iam/auth/login-methods?tenantCode=DEMO")
    modes_off = [m.get("mode") for m in (lm_off or {}).get("data", {}).get("methods", [])]
    check("E4 login-methods 摘除 PASSWORD 保留 OIDC", "PASSWORD" not in modes_off and "OIDC" in modes_off,
          "modes=%s" % modes_off)

    st, on = req("PATCH", "/api/v1/iam/tenants/1/login-policy",
                 {"localLoginEnabled": True}, token=admin_token)
    check("E5 恢复本地登录开关", (on or {}).get("code") == "0", "code=%s" % (on or {}).get("code"))

    code, _ = login("EMP1002", DEMO_PWD)
    check("E6 恢复后登录正常", code == "0", "code=" + code)

    # ============ F. 审计 ============
    st, ok_logs = req("GET", "/api/v1/iam/audit-logs?eventType=LOGIN_SUCCESS&page=1&size=3", token=admin_token)
    ok_cnt = len((((ok_logs or {}).get("data") or {}).get("items")) or [])
    check("F1 LOGIN_SUCCESS 审计已落库", ok_cnt >= 1, "条数=%s" % ok_cnt)
    st, fail_logs = req("GET", "/api/v1/iam/audit-logs?eventType=LOGIN_FAILURE&page=1&size=3", token=admin_token)
    fail_cnt = len((((fail_logs or {}).get("data") or {}).get("items")) or [])
    check("F2 LOGIN_FAILURE 审计已落库", fail_cnt >= 1, "条数=%s" % fail_cnt)

    # ============ 汇总 ============
    total = len(results)
    passed = sum(1 for _, ok, _ in results if ok)
    print("\n===== 验收结果：%d/%d 通过 =====" % (passed, total))
    for name, ok, detail in results:
        if not ok:
            print("  失败项: " + name + "  | " + str(detail))
    sys.exit(0 if passed == total else 1)


if __name__ == "__main__":
    main()
