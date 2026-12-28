# -*- coding: utf-8 -*-
"""账密登录功能验收测试脚本（对齐登录功能详细设计 §4.2 状态机）。

覆盖链路：
  A. 基础链路：JWKS / 登录模式发现 / 正常登录 / me / 业务接口 / 未认证拒绝
  B. 防枚举：真实账号错误密码与不存在账号返回同一错误码
     （使用独立探针账号，不消耗共享 admin/EMP 账号的失败次数）
  C. 开户激活链路：建号(PENDING_ACTIVATION) → 登录被拒 → enable 激活
     → 管理员重置 → 临时密码登录(强改密受限令牌) → 本人改密 → 新密码正常登录
  D. 锁定链路：连续失败达到阈值锁定 → 正确密码仍被拒 → 管理员解锁 → 恢复登录
  E. 租户策略：关闭本地登录按状态机拒绝 / login-methods 摘除 PASSWORD 保留 OIDC / 恢复
  F. 审计：按本次测试账号过滤校验 LOGIN_SUCCESS / LOGIN_FAILURE
  脚本会创建唯一测试账号，finally 中停用测试账号并恢复测试前的租户本地登录策略；
  不依赖固定租户 ID、固定日期或历史累计审计记录。

用法：python scripts/qa_login_test.py [base_url]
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
QA_USER = "qa_login_" + STAMP
PROBE_USER = "qa_probe_" + STAMP
QA_NEW_PWD = "QaLogin@2026x!"
WRONG_PWD = "Wrong@Pwd123!"

results = []


def req(method, path, body=None, token=None):
    """发起 HTTP 请求，返回 (http_status, 响应dict)。网络/解析错误返回 (0/HTTP码, None)。"""
    url = BASE + path
    data = json.dumps(body).encode("utf-8") if body is not None else None
    r = urllib.request.Request(url, data=data, method=method)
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


def login(username, password, tenant_code=None):
    """执行登录并返回 (code, data)。"""
    body = {"username": username, "password": password}
    if tenant_code:
        body["tenantCode"] = tenant_code
    _, d = req("POST", "/api/v1/iam/auth/login", body)
    if d is None:
        return "NETWORK_ERROR", None
    return d.get("code"), d.get("data")


def account_detail(token, account_id):
    """查询账号详情，失败返回 None。"""
    if account_id is None:
        return None
    _, d = req("GET", "/api/v1/iam/accounts/%s" % account_id, token=token)
    if (d or {}).get("code") != "0":
        return None
    data = d.get("data")
    return data if isinstance(data, dict) else None


def disable_test_account(token, account_id, label):
    """停用本次测试创建的账号并校验结果。"""
    if account_id is None:
        return
    acc = account_detail(token, account_id)
    if not acc:
        check("清理: 停用%s" % label, False, "无法读取账号详情")
        return
    if acc.get("status") == "DISABLED":
        check("清理: 停用%s" % label, True, "已处于 DISABLED")
        return
    _, d = req("POST", "/api/v1/iam/accounts/%s/disable" % account_id,
               {"version": acc.get("version", 0)}, token=token)
    check("清理: 停用%s" % label, (d or {}).get("code") == "0",
          "code=%s" % (d or {}).get("code"))


def main():
    admin_token = None
    tenant_id = None
    baseline_policy = None
    policy_changed = False
    qa_id = None
    probe_id = None

    try:
        # ============ A. 基础链路 ============
        st, jwks = req("GET", "/.well-known/jwks")
        kids = [k.get("kid") for k in (jwks or {}).get("keys", []) if isinstance(k, dict)]
        check("A1 JWKS 端点可用且含 platform kid",
              st == 200 and any(k and k.startswith("platform-") for k in kids),
              "http=%s kids=%s" % (st, kids))

        _, lm = req("GET", "/api/v1/iam/auth/login-methods")
        methods = ((lm or {}).get("data") or {}).get("methods") or []
        check("A2 登录模式发现(不带租户)返回空清单(不泄露租户存在性)",
              (lm or {}).get("code") == "0" and len(methods) == 0,
              "methods=%s" % [m.get("mode") for m in methods if isinstance(m, dict)])

        _, lm2 = req("GET", "/api/v1/iam/auth/login-methods?tenantCode=DEMO")
        modes2 = [m.get("mode") for m in (((lm2 or {}).get("data") or {}).get("methods") or [])
                  if isinstance(m, dict)]
        check("A3 登录模式发现(DEMO租户)含 PASSWORD+OIDC",
              (lm2 or {}).get("code") == "0" and set(modes2) == {"PASSWORD", "OIDC"},
              "modes=%s" % modes2)

        code_login, admin_data = login("admin", DEMO_PWD)
        admin_token = (admin_data or {}).get("accessToken")
        check("A4 admin 正常登录签发令牌",
              code_login == "0" and bool(admin_token)
              and (admin_data or {}).get("mustChangePassword") is False,
              "code=%s mustChange=%s" % (code_login, (admin_data or {}).get("mustChangePassword")))
        if not admin_token:
            raise RuntimeError("admin 登录失败，无法继续执行会修改数据的用例")

        st, me = req("GET", "/api/v1/iam/auth/me", token=admin_token)
        me_data = (me or {}).get("data") or {}
        tenant_id = me_data.get("tenantId")
        check("A6 平台令牌访问 /auth/me 返回主体与租户",
              st == 200 and (me or {}).get("code") == "0" and me_data.get("accountId") is not None
              and tenant_id is not None,
              "accountId=%s tenantId=%s" % (me_data.get("accountId"), tenant_id))
        if tenant_id is None:
            raise RuntimeError("无法从 /auth/me 解析租户 ID，不能安全隔离租户策略测试")

        _, pol = req("GET", "/api/v1/iam/tenants/%s/login-policy" % tenant_id, token=admin_token)
        policy_data = (pol or {}).get("data") or {}
        baseline_policy = policy_data.get("localLoginEnabled")
        check("A0 读取当前租户本地登录策略",
              (pol or {}).get("code") == "0" and isinstance(baseline_policy, bool),
              "tenantId=%s localLoginEnabled=%s" % (tenant_id, baseline_policy))
        if baseline_policy is not True:
            raise RuntimeError("测试前本地登录策略未开启，脚本不会擅自放宽共享租户策略")

        code, data = login("EMP1001", DEMO_PWD, "DEMO")
        check("A5 EMP1001 带 tenantCode 登录成功",
              code == "0" and bool((data or {}).get("accessToken")), "code=" + str(code))

        st, me_anon = req("GET", "/api/v1/iam/auth/me")
        check("A7 无令牌访问 /auth/me 被拒", st in (401, 403), "http=%s" % st)

        st, tree = req("GET", "/api/v1/hrm/organizations/tree", token=admin_token)
        check("A8 平台令牌访问 HRM 业务接口", st == 200 and (tree or {}).get("code") == "0",
              "http=%s" % st)
        st, accs = req("GET", "/api/v1/iam/accounts?pageNum=1&pageSize=5", token=admin_token)
        check("A9 平台令牌访问 IAM 账号列表", st == 200 and (accs or {}).get("code") == "0",
              "http=%s" % st)

        # ============ B. 防枚举（独立探针账号，不污染共享账号） ============
        _, probe_created = req("POST", "/api/v1/iam/accounts", {
            "username": PROBE_USER, "displayName": "登录防枚举探针账号", "accountType": "INTERNAL",
        }, token=admin_token)
        probe_data = (probe_created or {}).get("data") or {}
        probe_id = probe_data.get("id")
        if probe_id is not None:
            req("POST", "/api/v1/iam/accounts/%s/enable" % probe_id,
                {"version": probe_data.get("version", 0)}, token=admin_token)
        code_bad, _ = login(PROBE_USER, WRONG_PWD, "DEMO")
        code_nouser, _ = login("no_such_user_" + STAMP, WRONG_PWD, "DEMO")
        check("B1 存在账号错误密码返回 iam.credential.invalid",
              probe_id is not None and code_bad == "iam.credential.invalid",
              "probeId=%s code=%s" % (probe_id, code_bad))
        check("B2 不存在账号同样返回 iam.credential.invalid(防枚举)",
              code_nouser == "iam.credential.invalid", "code=" + str(code_nouser))

        # ============ C. 开户激活链路(设计 §4.2 / §6.1) ============
        _, created = req("POST", "/api/v1/iam/accounts", {
            "username": QA_USER, "displayName": "登录验收测试账号", "accountType": "INTERNAL",
        }, token=admin_token)
        qa_data = (created or {}).get("data") or {}
        qa_id = qa_data.get("id")
        check("C1 管理员创建测试账号", (created or {}).get("code") == "0" and bool(qa_id),
              "id=%s code=%s" % (qa_id, (created or {}).get("code")))
        if qa_id is None:
            raise RuntimeError("测试账号创建失败")

        qa = account_detail(admin_token, qa_id) or {}
        check("C1b 新账号初始状态为 PENDING_ACTIVATION",
              qa.get("status") == "PENDING_ACTIVATION", "status=%s" % qa.get("status"))

        code, _ = login(QA_USER, QA_NEW_PWD, "DEMO")
        check("C2 PENDING_ACTIVATION 登录被拒(iam.account.pending-activation)",
              code == "iam.account.pending-activation", "code=" + str(code))

        _, enabled = req("POST", "/api/v1/iam/accounts/%s/enable" % qa_id,
                         {"version": qa.get("version", 0)}, token=admin_token)
        check("C3 管理员启用账号激活为 ACTIVE",
              (enabled or {}).get("code") == "0"
              and ((enabled or {}).get("data") or {}).get("status") == "ACTIVE",
              "code=%s" % (enabled or {}).get("code"))

        # 管理员重置读取的是凭据 version，新账号初始凭据版本为 1（不是账号 version 0）。
        _, reset = req("POST", "/api/v1/iam/admin/accounts/%s/password/reset" % qa_id,
                       {"version": 1}, token=admin_token)
        reset_data = (reset or {}).get("data")
        temp_pwd = reset_data.get("temporaryPassword") if isinstance(reset_data, dict) else reset_data
        check("C4 管理员重置密码返回一次性临时密码",
              (reset or {}).get("code") == "0" and bool(temp_pwd),
              "code=%s" % (reset or {}).get("code"))
        if not temp_pwd:
            raise RuntimeError("管理员重置密码失败")

        code, data = login(QA_USER, temp_pwd, "DEMO")
        qa_token = (data or {}).get("accessToken")
        check("C5 临时密码登录返回强改密标记 mustChangePassword=true",
              code == "0" and (data or {}).get("mustChangePassword") is True,
              "code=%s mustChange=%s" % (code, (data or {}).get("mustChangePassword")))

        st, denied = req("GET", "/api/v1/iam/accounts?pageNum=1&pageSize=5", token=qa_token)
        check("C6 强改密受限令牌无权限访问业务接口",
              st in (401, 403) or (denied or {}).get("code") not in (None, "0"),
              "http=%s code=%s" % (st, (denied or {}).get("code")))

        st, changed = req("POST", "/api/v1/iam/account/%s/password/change" % qa_id,
                          {"oldPassword": temp_pwd, "newPassword": QA_NEW_PWD}, token=qa_token)
        check("C7 受限令牌本人改密成功", (changed or {}).get("code") == "0",
              "code=%s" % (changed or {}).get("code"))

        qa_now = account_detail(admin_token, qa_id) or {}
        check("C8 改密后账号保持 ACTIVE(幂等激活)", qa_now.get("status") == "ACTIVE",
              "status=%s" % qa_now.get("status"))

        # 先验证旧临时密码失效，再用新密码成功登录：成功登录会清零失败计数，供 D 段从 0 开始。
        code_old, _ = login(QA_USER, temp_pwd, "DEMO")
        check("C10 旧临时密码已失效", code_old == "iam.credential.invalid", "code=" + str(code_old))

        code, data = login(QA_USER, QA_NEW_PWD, "DEMO")
        check("C9 新密码登录 mustChangePassword=false",
              code == "0" and (data or {}).get("mustChangePassword") is False,
              "code=%s mustChange=%s" % (code, (data or {}).get("mustChangePassword")))

        # ============ D. 锁定链路（C9 成功后失败计数为 0，固定 5 次错误触发锁定） ============
        for _ in range(5):
            login(QA_USER, WRONG_PWD, "DEMO")
        code_locked, _ = login(QA_USER, QA_NEW_PWD, "DEMO")
        check("D1 连错5次后正确密码也返回 iam.account.locked",
              code_locked == "iam.account.locked", "code=" + str(code_locked))

        qa = account_detail(admin_token, qa_id) or {}
        _, unlocked = req("POST", "/api/v1/iam/accounts/%s/unlock" % qa_id,
                          {"version": qa.get("version", 0)}, token=admin_token)
        check("D2 管理员解锁成功", (unlocked or {}).get("code") == "0",
              "code=%s status=%s" % ((unlocked or {}).get("code"),
                                     ((unlocked or {}).get("data") or {}).get("status")))

        code, _ = login(QA_USER, QA_NEW_PWD, "DEMO")
        check("D3 解锁后登录恢复", code == "0", "code=" + str(code))
        code, _ = login(QA_USER, QA_NEW_PWD, "DEMO")
        qa_after = account_detail(admin_token, qa_id) or {}
        check("D4 解锁后账号状态回到 ACTIVE", code == "0" and qa_after.get("status") == "ACTIVE",
              "status=%s" % qa_after.get("status"))

        # ============ E. 租户策略开关（finally 兜底恢复原始策略） ============
        _, off = req("PATCH", "/api/v1/iam/tenants/%s/login-policy" % tenant_id,
                     {"localLoginEnabled": False}, token=admin_token)
        policy_changed = (off or {}).get("code") == "0"
        check("E2 关闭本地登录开关", policy_changed, "code=%s" % (off or {}).get("code"))

        code_off, _ = login("EMP1002", DEMO_PWD, "DEMO")
        check("E3 关闭后登录返回 iam.login.method-disabled",
              code_off == "iam.login.method-disabled", "code=" + str(code_off))

        _, lm_off = req("GET", "/api/v1/iam/auth/login-methods?tenantCode=DEMO")
        modes_off = [m.get("mode") for m in (((lm_off or {}).get("data") or {}).get("methods") or [])
                     if isinstance(m, dict)]
        check("E4 login-methods 摘除 PASSWORD 保留 OIDC",
              "PASSWORD" not in modes_off and "OIDC" in modes_off, "modes=%s" % modes_off)

        _, on = req("PATCH", "/api/v1/iam/tenants/%s/login-policy" % tenant_id,
                    {"localLoginEnabled": True}, token=admin_token)
        if (on or {}).get("code") == "0":
            policy_changed = False
        check("E5 恢复本地登录开关", (on or {}).get("code") == "0",
              "code=%s" % (on or {}).get("code"))

        code, _ = login("EMP1002", DEMO_PWD, "DEMO")
        check("E6 恢复后登录正常", code == "0", "code=" + str(code))

        # ============ F. 审计（按本次新账号过滤，不依赖历史累计条数） ============
        _, ok_logs = req("GET", "/api/v1/iam/audit-logs?eventType=LOGIN_SUCCESS&accountId=%s&page=1&size=10"
                         % qa_id, token=admin_token)
        ok_items = (((ok_logs or {}).get("data") or {}).get("items")) or []
        check("F1 本次账号 LOGIN_SUCCESS 审计已落库",
              (ok_logs or {}).get("code") == "0"
              and any(str(it.get("accountId")) == str(qa_id) for it in ok_items),
              "条数=%s" % len(ok_items))

        _, fail_logs = req("GET", "/api/v1/iam/audit-logs?eventType=LOGIN_FAILURE&accountId=%s&page=1&size=10"
                           % qa_id, token=admin_token)
        fail_items = (((fail_logs or {}).get("data") or {}).get("items")) or []
        check("F2 本次账号 LOGIN_FAILURE 审计已落库",
              (fail_logs or {}).get("code") == "0"
              and any(str(it.get("accountId")) == str(qa_id) for it in fail_items),
              "条数=%s" % len(fail_items))
    except Exception as exc:
        check("脚本执行未中断", False, repr(exc))
    finally:
        if admin_token and tenant_id is not None and policy_changed:
            _, restored = req("PATCH", "/api/v1/iam/tenants/%s/login-policy" % tenant_id,
                              {"localLoginEnabled": baseline_policy}, token=admin_token)
            check("清理: 恢复租户本地登录策略到测试前状态",
                  (restored or {}).get("code") == "0", "code=%s" % (restored or {}).get("code"))
        if admin_token:
            disable_test_account(admin_token, qa_id, "QA 测试账号")
            disable_test_account(admin_token, probe_id, "防枚举探针账号")

    # ============ 汇总 ============
    total = len(results)
    passed = sum(1 for _, ok, _ in results if ok)
    print("\n===== 验收结果：%d/%d 通过 =====" % (passed, total))
    for name, ok, _ in results:
        if not ok:
            print("  失败项: " + name)
    return 0 if total > 0 and passed == total else 1


if __name__ == "__main__":
    sys.exit(main())
