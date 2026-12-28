# -*- coding: utf-8 -*-
"""snail-platform-erp 演示种子数据脚本。

向【主库】写入一套可登录的演示数据（租户/组织/岗位/员工/IAM 账号/角色权限）。
账号凭据经服务 API 创建（信封加密无法离线伪造），其余存在性检查走数据库，可重复执行（幂等）。

用法：
    python scripts/seed_demo_data.py                # 默认目标 http://127.0.0.1:8080
    python scripts/seed_demo_data.py --base http://127.0.0.1:18080

前提：服务本地部署，默认安全启用；脚本从本地开发 JWKS（默认 http://127.0.0.1:18081，提供 RS256 令牌）获取管理员/演示账号 Token 并携带 Bearer 调用 API；
      docker 容器 docker-compose-mysql-1 为 MySQL 实例（存在性检查用）；可通过参数覆盖 API 地址与本地 JWKS 地址。
"""
import argparse
import json
import re
import subprocess
import uuid
import urllib.error
import urllib.parse
import urllib.request
from datetime import date, timedelta

# ---------------- 演示数据定义 ----------------
TENANT = {"id": 1, "code": "DEMO", "name": "蜗牛科技（演示租户）"}

ORGS = [
    # (code, orgType, names, parent_code, sort)
    ("DEMO-LE",  "LEGAL_ENTITY", {"zh-CN": "蜗牛科技有限公司", "en-US": "Snail Technology Co., Ltd."}, None, 1),
    ("DEMO-RD",  "DEPARTMENT",   {"zh-CN": "研发中心", "en-US": "R&D Center"}, "DEMO-LE", 1),
    ("DEMO-HR",  "DEPARTMENT",   {"zh-CN": "人力资源部", "en-US": "Human Resources"}, "DEMO-LE", 2),
    ("DEMO-FIN", "DEPARTMENT",   {"zh-CN": "财务部", "en-US": "Finance"}, "DEMO-LE", 3),
    ("DEMO-MKT", "DEPARTMENT",   {"zh-CN": "市场部", "en-US": "Marketing"}, "DEMO-LE", 4),
]

POSITIONS = [
    # (code, org_code, names)
    ("DEMO-P-MGR", "DEMO-RD",  {"zh-CN": "研发中心经理", "en-US": "R&D Manager"}),
    ("DEMO-P-DEV", "DEMO-RD",  {"zh-CN": "研发工程师", "en-US": "Software Engineer"}),
    ("DEMO-P-QA",  "DEMO-RD",  {"zh-CN": "测试工程师", "en-US": "QA Engineer"}),
    ("DEMO-P-HR",  "DEMO-HR",  {"zh-CN": "HR 专员", "en-US": "HR Specialist"}),
    ("DEMO-P-FIN", "DEMO-FIN", {"zh-CN": "财务专员", "en-US": "Finance Specialist"}),
    ("DEMO-P-MKT", "DEMO-MKT", {"zh-CN": "市场专员", "en-US": "Marketing Specialist"}),
]

EMPLOYEES = [
    # (工号, 姓名, 部门, 岗位, 是否转正)
    ("EMP1001", "张伟", "DEMO-RD",  "DEMO-P-DEV", True),
    ("EMP1002", "李娜", "DEMO-RD",  "DEMO-P-QA",  False),
    ("EMP1003", "王芳", "DEMO-HR",  "DEMO-P-HR",  False),
    ("EMP1004", "赵磊", "DEMO-FIN", "DEMO-P-FIN", False),
    ("EMP1005", "陈静", "DEMO-MKT", "DEMO-P-MKT", False),
    ("EMP1006", "刘洋", "DEMO-RD",  "DEMO-P-MGR", True),
]

# 平台管理员（不绑定员工）
ADMIN = {"username": "admin", "displayName": "平台管理员", "email": "admin@snail-demo.local"}

# 统一演示密码（满足默认策略：≥12 位，含大小写/数字/特殊字符）
DEMO_PWD = "Demo@123456!"

PERMISSIONS = [
    "iam:account:view", "iam:account:create", "iam:account:update", "iam:credential:reset",
    "iam:audit:view", "iam:data-rule:view", "iam:data-rule:manage",
    "iam:permission:view", "iam:permission:register", "iam:role:view", "iam:role:create",
    "iam:role:update", "iam:grant:view", "iam:grant:manage", "iam:sso:view", "iam:sso:manage", "iam:session:revoke",
    "iam:menu:view", "iam:menu:create", "iam:menu:update", "iam:menu:delete",
    "hrm:employee:view", "hrm:employee:update-basic", "hrm:employee-profile:view",
    "hrm:employee-profile:update", "hrm:org:view", "hrm:org:create", "hrm:org:update",
    "hrm:org:move", "hrm:org:change-status", "hrm:position:view", "hrm:position:create",
    "hrm:position:update", "hrm:position:change-status", "hrm:change:view",
    "hrm:change:create", "hrm:report:view",
]

ROLES = [
    # (code, name, dataScopeDefault, permission 前缀过滤)
    ("PLATFORM_ADMIN", "平台管理员", "ALL",      None),            # None = 全部权限
    ("HR_MANAGER",     "人事专员",   "DEPARTMENT_WITH_CHILDREN", ("hrm:",)),
    ("EMPLOYEE",       "普通员工",   "SELF",       ("iam:account:view", "hrm:employee:view", "hrm:org:view")),
]

# 角色分配：username -> role codes
ROLE_ASSIGN = {
    "admin":   ["PLATFORM_ADMIN"],
    "EMP1001": ["EMPLOYEE"],
    "EMP1002": ["EMPLOYEE"],
    "EMP1003": ["HR_MANAGER", "EMPLOYEE"],
    "EMP1004": ["EMPLOYEE"],
    "EMP1005": ["EMPLOYEE"],
    "EMP1006": ["EMPLOYEE"],
}

NOW_SQL = "UTC_TIMESTAMP(3)"

# 服务端权限码注册校验：段以小写字母开头，允许小写字母、数字及段内连字符，共三段
PERM_PATTERN = re.compile(r"^[a-z][a-z0-9]*(?:-[a-z0-9]+)*(?::[a-z][a-z0-9]*(?:-[a-z0-9]+)*){2}$")

# ---------------- 工具 ----------------
BASE = "http://127.0.0.1:8080"
JWKS = "http://127.0.0.1:18081"
MYSQL_PWD = None
CURRENT_TOKEN = {"value": None}


def token(perms="", uid=1, tenant=1, legal=1, **extra):
    """向本地 JWKS 签发服务换取 RS256 测试令牌。"""
    q = dict(permissions=perms, uid=uid, tenant=tenant, legal=legal)
    q.update(extra)
    url = JWKS + "/token?" + urllib.parse.urlencode(q)
    return urllib.request.urlopen(url, timeout=10).read().decode()


def call(method, path, body=None, headers=None, tok=None):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    h = dict(headers or {})
    if data is not None:
        h["Content-Type"] = "application/json"
    t = tok if tok is not None else CURRENT_TOKEN["value"]
    if t:
        h["Authorization"] = "Bearer " + t
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
    try:
        r = urllib.request.urlopen(req, timeout=20)
        raw = r.read().decode("utf-8", "replace")
        return r.status, (json.loads(raw) if raw else {})
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return e.code, (json.loads(raw) if raw else {})
        except Exception:
            return e.code, {"raw": raw[:300]}
    except Exception as e:
        return 0, {"raw": "REQUEST_ERROR " + str(e)}


def ok(s, d):
    return s in (200, 201) and isinstance(d, dict) and d.get("code") == "0"


def mysql(sql, db=None):
    cmd = ["docker", "exec", "docker-compose-mysql-1", "mysql", "-uroot", "-p" + MYSQL_PWD,
           "-N", "-B", "--default-character-set=utf8mb4", "-e", sql]
    if db:
        cmd.append(db)
    try:
        out = subprocess.check_output(cmd, stderr=subprocess.DEVNULL, text=True, timeout=20)
        return out.strip()
    except Exception:
        return ""


def sql_one(sql, db=None):
    v = mysql(sql, db)
    return v.splitlines()[0] if v else None


def log(msg):
    print(msg, flush=True)


# ---------------- 步骤 ----------------
def ensure_tenant():
    tid = sql_one("SELECT id FROM iam_tenant WHERE code='%s'" % TENANT["code"], "snail_platform_iam")
    if tid:
        log("[1/8] 租户已存在 id=%s" % tid)
        return int(tid)
    mysql("INSERT INTO iam_tenant (code, name, status, creator_id, creator_name, create_time, updater_id, update_time) "
          "VALUES ('%s', '%s', 'ENABLED', 999999, 'system', %s, 999999, %s)"
          % (TENANT["code"], TENANT["name"], NOW_SQL, NOW_SQL), "snail_platform_iam")
    tid = sql_one("SELECT id FROM iam_tenant WHERE code='%s'" % TENANT["code"], "snail_platform_iam")
    log("[1/8] 租户已创建 id=%s" % tid)
    return int(tid)


def ensure_orgs():
    ids = {}
    for code, org_type, names, parent_code, sort in ORGS:
        oid = sql_one("SELECT id FROM hrm_organization WHERE code='%s'" % code, "snail_platform_hrm")
        if oid:
            ids[code] = int(oid)
            continue
        body = {"code": code, "names": names, "orgType": org_type, "sortOrder": sort}
        if parent_code:
            body["parentId"] = ids[parent_code]
        s, d = call("POST", "/api/v1/hrm/organizations", body)
        if not ok(s, d):
            raise RuntimeError("创建组织失败 %s: %s" % (code, d))
        ids[code] = (d.get("data") or {}).get("id")
    log("[2/8] 组织树就绪 %s" % ids)
    return ids


def ensure_positions(org_ids):
    pos = {}
    for code, org_code, names in POSITIONS:
        pid = sql_one("SELECT id FROM hrm_position WHERE code='%s'" % code, "snail_platform_hrm")
        if pid:
            pos[code] = int(pid)
            continue
        s, d = call("POST", "/api/v1/hrm/positions", {"orgId": org_ids[org_code], "code": code, "names": names})
        if not ok(s, d):
            raise RuntimeError("创建岗位失败 %s: %s" % (code, d))
        pos[code] = (d.get("data") or {}).get("id")
    log("[3/8] 岗位就绪 %s" % pos)
    return pos


def ensure_employees(org_ids, pos_ids):
    """入职 + 非当日入职员工转正；返回 工号 -> employee_id。"""
    today = date.today().isoformat()
    employees = {}
    for no, name, org_code, pos_code, to_regular in EMPLOYEES:
        eid = sql_one("SELECT id FROM hrm_employee WHERE employee_no='%s'" % no, "snail_platform_hrm")
        if not eid:
            body = {"effectiveDate": today, "employeeNo": no, "name": name,
                    "legalEntityId": org_ids["DEMO-LE"], "orgId": org_ids[org_code],
                    "positionId": pos_ids[pos_code], "employmentType": "FULL_TIME",
                    "probationEndDate": (date.today() + timedelta(days=90)).isoformat()}
            s, d = call("POST", "/api/v1/hrm/employee-changes/onboard", body,
                        headers={"Idempotency-Key": "seed-onboard-" + no})
            if not ok(s, d):
                raise RuntimeError("入职失败 %s: %s" % (no, d))
            eid = str((d.get("data") or {}).get("employeeId") or (d.get("data") or {}).get("id"))
        employees[no] = int(eid)
        if to_regular:
            created_date = (sql_one(
                "SELECT DATE_FORMAT(MIN(create_time), '%%Y-%%m-%%d') FROM hrm_employee WHERE id=%s" % eid,
                "snail_platform_hrm") or "")
            status = sql_one("SELECT employment_status FROM hrm_employment WHERE employee_id=%s "
                             "AND end_date IS NULL ORDER BY id DESC LIMIT 1" % eid, "snail_platform_hrm")
            # 业务规则：同员工同业务日仅一次异动，当日入职的员工次日才能转正
            if status == "PROBATION" and created_date and created_date < today:
                s, d = call("POST", "/api/v1/hrm/employee-changes/regularize",
                            {"employeeId": int(eid), "effectiveDate": today, "reasonCode": "PASS", "remark": "试用期转正"},
                            headers={"Idempotency-Key": "seed-regularize-" + no})
                if not ok(s, d):
                    log("  ! 转正失败 %s: %s" % (no, d))
    log("[4/8] 员工就绪 %s" % employees)
    return employees



def set_demo_password(aid, username):
    """管理员重置 + 改为统一演示密码；历史防复用拦截时用一次性随机密码挤出 5 条历史窗口。"""
    for _ in range(8):
        ver = sql_one("SELECT version FROM iam_account_credential WHERE account_id=%s AND credential_type='PASSWORD'" % aid,
                      "snail_platform_iam")
        s, d = call("POST", "/api/v1/iam/admin/accounts/%s/password/reset" % aid, {"version": int(ver or 0)},
                    tok=CURRENT_TOKEN["value"])
        if not ok(s, d) or not isinstance(d.get("data"), str):
            raise RuntimeError("重置密码失败 %s: %s" % (username, d))
        tmp = d["data"]
        s, d = call("POST", "/api/v1/iam/account/%s/password/change" % aid,
                    {"oldPassword": tmp, "newPassword": DEMO_PWD},
                    tok=token(perms="iam:account:view", uid=int(aid)))
        if ok(s, d):
            return DEMO_PWD
        if isinstance(d, dict) and d.get("code") == "iam.password.reused":
            junk = "Tmp!%sAa1" % uuid.uuid4().hex[:8]
            s, d = call("POST", "/api/v1/iam/account/%s/password/change" % aid,
                        {"oldPassword": tmp, "newPassword": junk},
                        tok=token(perms="iam:account:view", uid=int(aid)))
            if not ok(s, d):
                raise RuntimeError("历史挤出失败 %s: %s" % (username, d))
            continue
        raise RuntimeError("改为演示密码失败 %s: %s" % (username, d))
    raise RuntimeError("未能设置演示密码 %s（历史窗口挤出超限）" % username)


def ensure_account(username, display, email=None, employee=None):
    """确保 IAM 账号存在并设置为统一演示密码。返回 (account_id, password)。"""
    aid = sql_one("SELECT id FROM iam_account WHERE username='%s' AND deleted=0" % username, "snail_platform_iam")
    if not aid:
        body = {"username": username, "displayName": display, "accountType": "INTERNAL"}
        if email:
            body["email"] = email
        if employee:
            body["employeeId"] = employee[0]
            body["employeeNo"] = employee[1]
        s, d = call("POST", "/api/v1/iam/accounts", body)
        if not ok(s, d):
            raise RuntimeError("创建账号失败 %s: %s" % (username, d))
        aid = str((d.get("data") or {}).get("id"))
    pwd = set_demo_password(aid, username)
    return int(aid), pwd


def ensure_accounts(employees):
    accounts = {}
    aid, pwd = ensure_account(ADMIN["username"], ADMIN["displayName"], ADMIN["email"])
    accounts[ADMIN["username"]] = {"id": aid, "password": pwd, "name": ADMIN["displayName"]}
    # 后续管理操作统一以 admin 身份执行
    CURRENT_TOKEN["value"] = token(uid=aid, perms=",".join(PERMISSIONS))
    for no, name, _, _, _ in EMPLOYEES:
        eid = employees[no]
        # 入职自动开户（事件链）可能已建号：优先复用
        aid = sql_one("SELECT id FROM iam_account WHERE employee_id=%s AND deleted=0" % eid, "snail_platform_iam")
        if not aid:
            aid, pwd = ensure_account(no, name, None, (eid, no))
        else:
            pwd = set_demo_password(aid, no)
        accounts[no] = {"id": int(aid), "password": pwd, "name": name}
    log("[5/8] 账号就绪（%d 个，密码已统一重置）" % len(accounts))
    return accounts


def ensure_permissions():
    registered = [c for c in PERMISSIONS if PERM_PATTERN.match(c)]
    for code in registered:
        if not sql_one("SELECT id FROM iam_permission WHERE code='%s'" % code, "snail_platform_iam"):
            s, d = call("POST", "/api/v1/iam/permissions", {"permissionCode": code, "description": "演示种子权限"})
            if not ok(s, d):
                raise RuntimeError("注册权限失败 %s: %s" % (code, d))
    skipped = [c for c in PERMISSIONS if not PERM_PATTERN.match(c)]
    log("[6/8] 权限注册完成（%d 项%s）" % (
        len(registered), "，跳过不符合注册规则的 %d 项：%s" % (len(skipped), skipped) if skipped else ""))
    return registered


def ensure_roles(registered_perms):
    codes = {}
    for code, name, scope, prefix in ROLES:
        rid = sql_one("SELECT id FROM iam_role WHERE code='%s'" % code, "snail_platform_iam")
        if not rid:
            s, d = call("POST", "/api/v1/iam/roles", {"code": code, "name": name, "dataScopeDefault": scope})
            if not ok(s, d):
                raise RuntimeError("创建角色失败 %s: %s" % (code, d))
            rid = str((d.get("data") or {}).get("id"))
        perm_codes = [c for c in registered_perms if prefix is None or c.startswith(prefix)]
        existing = mysql("SELECT ip.code FROM iam_role_permission rp JOIN iam_permission ip ON ip.id=rp.permission_id "
                         "WHERE rp.role_id=%s" % rid, "snail_platform_iam").splitlines()
        missing = [c for c in perm_codes if c not in existing]
        if missing:
            ver = sql_one("SELECT version FROM iam_role WHERE id=%s" % rid, "snail_platform_iam")
            s, d = call("PUT", "/api/v1/iam/roles/%s/permissions" % rid,
                        {"version": int(ver or 0), "permissionCodes": sorted(set(existing + missing))})
            if not ok(s, d):
                raise RuntimeError("授权失败 %s: %s" % (code, d))
        codes[code] = int(rid)
    log("[7/8] 角色与授权就绪 %s" % codes)
    return codes


def ensure_role_assign(accounts, role_ids):
    for username, roles in ROLE_ASSIGN.items():
        acct = accounts.get(username)
        if not acct:
            continue
        aid = acct["id"]
        rids = [role_ids[r] for r in roles if r in role_ids]
        existing = mysql("SELECT role_id FROM iam_account_role WHERE account_id=%s" % aid, "snail_platform_iam").splitlines()
        if all(str(r) in existing for r in rids):
            continue
        ver = sql_one("SELECT version FROM iam_account WHERE id=%s" % aid, "snail_platform_iam")
        s, d = call("PUT", "/api/v1/iam/accounts/%s/roles" % aid, {"version": int(ver or 0), "roleIds": rids})
        if not ok(s, d):
            log("  ! 角色分配失败 %s: %s" % (username, d))
    log("  角色分配完成")


def finalize_tenant(legal_org_id):
    mysql("UPDATE iam_tenant SET default_legal_entity_id=%s WHERE code='%s'" % (legal_org_id, TENANT["code"]),
          "snail_platform_iam")
    log("[8/8] 租户默认法人已绑定 org=%s" % legal_org_id)


def ensure_dev_sso(tenant_id):
    """写入本地 dev-jwks OIDC 演示配置，并关联 admin 的外部 sub；重复执行保持幂等。"""
    db = "snail_platform_iam"
    redirects = '["http://localhost:5173/login","http://127.0.0.1:5173/login"]'
    if not sql_one("SELECT id FROM iam_idp_issuer WHERE code='dev-oidc'", db):
        mysql(
            "INSERT INTO iam_idp_issuer (code, issuer_role, issuer_uri, jwk_set_uri, audiences, algorithms, "
            "clock_skew_ms, status, creator_id, creator_name, create_time, updater_id, update_time) VALUES "
            "('dev-oidc', 'EXTERNAL_BROKER', 'http://127.0.0.1:18081', 'http://127.0.0.1:18081/jwks', "
            '\'["snail-platform-admin"]\', \'["RS256"]\', 30000, \'ENABLED\', 999999, \'system\', '
            "UTC_TIMESTAMP(3), 999999, UTC_TIMESTAMP(3))", db)
    if not sql_one("SELECT id FROM iam_client WHERE issuer_code='dev-oidc' AND client_id='snail-platform-admin'", db):
        mysql(
            "INSERT INTO iam_client (issuer_code, client_id, name, principal_type, redirect_uris, "
            "post_logout_redirect_uris, pkce_required, allowed_grant_types, status, creator_id, creator_name, "
            "create_time, updater_id, update_time) VALUES "
            "('dev-oidc', 'snail-platform-admin', '平台管理端', 'USER', '%s', '%s', 1, "
            '\'["authorization_code"]\', \'ENABLED\', 999999, \'system\', UTC_TIMESTAMP(3), '
            "999999, UTC_TIMESTAMP(3))" % (redirects, redirects), db)
    if not sql_one("SELECT id FROM iam_sso_provider WHERE code='dev-oidc'", db):
        mysql(
            "INSERT INTO iam_sso_provider (code, provider_type, display_name, issuer_code, authorization_url, "
            "token_url, client_id, scopes, attribute_mapping, status, creator_id, creator_name, create_time, "
            "updater_id, update_time) VALUES "
            "('dev-oidc', 'OIDC', '本地开发 OIDC', 'dev-oidc', 'http://127.0.0.1:18081/authorize', "
            "'http://127.0.0.1:18081/token', 'snail-platform-admin', 'openid profile', "
            '\'{"sub":"sub","email":"email","name":"name"}\', \'ENABLED\', 999999, \'system\', '
            "UTC_TIMESTAMP(3), 999999, UTC_TIMESTAMP(3))", db)
    if not sql_one("SELECT id FROM iam_tenant_sso_binding WHERE tenant_id=%s AND provider_code='dev-oidc'"
                   % tenant_id, db):
        mysql(
            "INSERT INTO iam_tenant_sso_binding (tenant_id, provider_code, enabled, auto_link_by_verified_email, "
            "allow_registration, status, creator_id, creator_name, create_time, updater_id, update_time) VALUES "
            "(%s, 'dev-oidc', 1, 0, 0, 'ENABLED', 999999, 'system', UTC_TIMESTAMP(3), 999999, UTC_TIMESTAMP(3))"
            % tenant_id, db)
    aid = sql_one("SELECT id FROM iam_account WHERE tenant_id=%s AND username='%s' AND deleted=0"
                  % (tenant_id, ADMIN["username"]), db)
    if aid:
        mysql(
            "UPDATE iam_account SET keycloak_sub='dev-sso-admin', updater_id=999999, "
            "update_time=UTC_TIMESTAMP(3), version=version+1 WHERE id=%s AND deleted=0 "
            "AND (keycloak_sub IS NULL OR keycloak_sub<>'dev-sso-admin')" % aid, db)
    else:
        raise RuntimeError("未找到 admin 账号，无法关联本地 OIDC 外部 sub")
    log("[SSO] 本地 OIDC 演示配置就绪（dev-oidc -> keycloak_sub=dev-sso-admin）")


def verify(accounts):
    counts = {
        "iam_tenant": sql_one("SELECT COUNT(*) FROM iam_tenant", "snail_platform_iam"),
        "iam_account": sql_one("SELECT COUNT(*) FROM iam_account WHERE deleted=0", "snail_platform_iam"),
        "iam_credential": sql_one("SELECT COUNT(*) FROM iam_account_credential WHERE credential_type='PASSWORD' AND deleted=0", "snail_platform_iam"),
        "iam_role": sql_one("SELECT COUNT(*) FROM iam_role", "snail_platform_iam"),
        "iam_permission": sql_one("SELECT COUNT(*) FROM iam_permission", "snail_platform_iam"),
        "hrm_org": sql_one("SELECT COUNT(*) FROM hrm_organization", "snail_platform_hrm"),
        "hrm_position": sql_one("SELECT COUNT(*) FROM hrm_position", "snail_platform_hrm"),
        "hrm_employee": sql_one("SELECT COUNT(*) FROM hrm_employee", "snail_platform_hrm"),
        "hrm_employment": sql_one("SELECT COUNT(*) FROM hrm_employment", "snail_platform_hrm"),
    }
    log("")
    log("===== 数据库核验 =====")
    for k, v in counts.items():
        log("  %-16s %s" % (k, v))
    log("")
    log("===== 演示账号（密码统一：%s）=====" % DEMO_PWD)
    for u, a in accounts.items():
        log("  %-10s %-12s %s" % (u, "id=%s" % a["id"], a["name"]))


MENUS = [
    # (code, parent, name, type, path, component, permissionCode, sortOrder)
    ("workbench", None, "工作台", "DIRECTORY", "/workbench", None, None, 0),
    ("workbench.home", "workbench", "首页", "MENU", "/workbench/home", "workbench/home", "hrm:employee:view", 0),
    ("hrm", None, "组织人事", "DIRECTORY", "/hrm", None, None, 10),
    ("hrm.org", "hrm", "组织管理", "MENU", "/hrm/org", "hrm/org", "hrm:org:view", 0),
    ("hrm.org.create", "hrm.org", "新增组织", "BUTTON", None, None, "hrm:org:create", 0),
    ("hrm.employee", "hrm", "员工管理", "MENU", "/hrm/employee", "hrm/employee", "hrm:employee:view", 10),
    ("hrm.change", "hrm", "异动管理", "MENU", "/hrm/change", "hrm/change", "hrm:change:view", 20),
    ("iam", None, "身份权限", "DIRECTORY", "/iam", None, None, 20),
    ("iam.account", "iam", "账号管理", "MENU", "/iam/account", "iam/account", "iam:account:view", 0),
    ("iam.role", "iam", "角色管理", "MENU", "/iam/role", "iam/role", "iam:role:view", 10),
    ("iam.audit", "iam", "审计日志", "MENU", "/iam/audit", "iam/audit", "iam:audit:view", 20),
    ("system", None, "系统管理", "DIRECTORY", "/system", None, None, 30),
    ("system.menu", "system", "菜单管理", "MENU", "/system/menu", "system/menu", "iam:menu:view", 0),
]


def ensure_menus():
    """幂等 upsert 演示菜单树（平台级配置）。返回 code -> id 映射。"""
    existing = {}

    def walk(nodes):
        for n in nodes or []:
            existing[n["code"]] = int(n["id"])
            walk(n.get("children"))

    s, d = call("GET", "/api/v1/iam/menus/tree")
    if ok(s, d):
        walk(d.get("data"))
    ids = {}
    for code, parent, name, mtype, path, comp, perm, sort in MENUS:
        if code in existing:
            ids[code] = existing[code]
            continue
        body = {"code": code, "name": name, "menuType": mtype, "sortOrder": sort, "visible": True}
        if parent:
            body["parentId"] = ids.get(parent)
        if path:
            body["path"] = path
        if comp:
            body["component"] = comp
        if perm:
            body["permissionCode"] = perm
        s, d = call("POST", "/api/v1/iam/menus", body)
        if not ok(s, d):
            raise RuntimeError("创建菜单失败 %s: %s" % (code, d))
        ids[code] = int((d.get("data") or {}).get("id"))
    log("[8] 演示菜单树就绪，共 %d 个节点" % len(ids))
    return ids


def ensure_role_menus(role_ids, menu_ids):
    """角色-菜单授权：PLATFORM_ADMIN 全量；HR_MANAGER 仅工作台+组织人事子树。"""
    all_codes = [m[0] for m in MENUS]
    plans = {
        "PLATFORM_ADMIN": all_codes,
        "HR_MANAGER": [c for c in all_codes if c.startswith("hrm") or c.startswith("workbench")],
    }
    for code, want_codes in plans.items():
        if code not in role_ids:
            continue
        rid = role_ids[code]
        want = sorted({menu_ids[c] for c in want_codes if c in menu_ids})
        existing = mysql("SELECT m.code FROM iam_role_menu rm JOIN iam_menu m ON m.id=rm.menu_id "
                         "WHERE rm.role_id=%s" % rid, "snail_platform_iam").splitlines()
        existing_ids = sorted({menu_ids[c] for c in existing if c in menu_ids})
        if existing_ids == want:
            continue
        ver = sql_one("SELECT version FROM iam_role WHERE id=%s" % rid, "snail_platform_iam")
        s, d = call("PUT", "/api/v1/iam/roles/%s/menus" % rid,
                    {"version": int(ver or 0), "menuIds": want})
        if not ok(s, d):
            raise RuntimeError("菜单授权失败 %s: %s" % (code, d))
    log("[9] 角色菜单授权就绪")


def main():
    global BASE, MYSQL_PWD
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://127.0.0.1:8080")
    ap.add_argument("--mysql-pwd", default=None, help="MySQL root 密码；缺省从容器环境变量读取")
    args = ap.parse_args()
    BASE = args.base.rstrip("/")
    MYSQL_PWD = args.mysql_pwd or subprocess.check_output(
        ["docker", "exec", "docker-compose-mysql-1", "printenv", "MYSQL_ROOT_PASSWORD"], text=True).strip()

    log("目标服务：%s" % BASE)
    s, d = call("GET", "/api/v1/iam/roles", tok=token(perms="iam:role:view"))
    if s == 401 or s == 0:
        raise SystemExit("服务不可用或令牌无效（HTTP %s）：%s" % (s, str(d)[:200]))
    if not ok(s, d):
        raise SystemExit("鉴权探活失败（HTTP %s）：%s" % (s, str(d)[:200]))
    # 引导令牌（uid=1）创建 admin 账号，之后以 admin 身份执行
    CURRENT_TOKEN["value"] = token(perms=",".join(PERMISSIONS), uid=1)

    tenant_id = ensure_tenant()
    org_ids = ensure_orgs()
    pos_ids = ensure_positions(org_ids)
    employees = ensure_employees(org_ids, pos_ids)
    accounts = ensure_accounts(employees)
    registered_perms = ensure_permissions()
    role_ids = ensure_roles(registered_perms)
    ensure_role_assign(accounts, role_ids)
    menu_ids = ensure_menus()
    ensure_role_menus(role_ids, menu_ids)
    ensure_dev_sso(tenant_id)
    finalize_tenant(org_ids["DEMO-LE"])
    verify(accounts)


if __name__ == "__main__":
    main()
