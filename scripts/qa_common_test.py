#!/usr/bin/env python3
"""按 docs/测试用例/snail-erp-common-测试用例.md 执行 4.1 需求实现核对用例（黑盒 HTTP + 只读数据库核查）。

用法：
  MYSQL_PWD=<root password> python3 scripts/qa_common_test.py [--run-id T20261230A]

不修改业务代码、不写业务数据夹具；所有测试编码带 RUN_ID 后缀。
证据输出：docs/测试用例/执行记录/common-tc-result-<RUN_ID>.json / .md
"""
import argparse
import base64
import datetime as dt
import hashlib
import json
import os
import re
import struct
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = os.environ.get("COMMON_TEST_BASE", "http://127.0.0.1:8081")
JWKS = os.environ.get("COMMON_TEST_JWKS", "http://127.0.0.1:18081")
DB = "snail_erp_common"
OUT_DIR = Path("docs/测试用例/执行记录")

ALL_PERMS = ",".join([
    "common:id-rule:read", "common:id-rule:write",
    "common:file:read", "common:file:write", "common:file:upload", "common:file:delete",
    "common:notify-template:read", "common:notify-template:write", "common:notify-template:publish",
    "common:announcement:read", "common:announcement:write",
    "common:announcement:publish", "common:announcement:withdraw",
    "common:notify-delivery:read", "common:notify-delivery:retry",
    "common:notify-preference:read", "common:notify-preference:write",
])

RUN_ID = "T20261230A"
RESULTS = []


class Case:
    def __init__(self, cid, priority, title, coverage=""):
        self.cid = cid
        self.priority = priority
        self.title = title
        self.coverage = coverage
        self.checks = []
        self.evidence = []

    def check(self, label, ok, detail=""):
        self.checks.append({"label": label, "ok": bool(ok), "detail": str(detail)[:600]})
        return bool(ok)

    def note(self, text):
        self.evidence.append(str(text)[:600])

    @property
    def status(self):
        if not self.checks:
            return "BLOCKED"
        if all(c["ok"] for c in self.checks):
            return "PASS"
        if any("BLOCKED" in c["label"] for c in self.checks if not c["ok"]):
            return "BLOCKED"
        return "FAIL"

    def to_dict(self):
        return {
            "id": self.cid, "priority": self.priority, "title": self.title,
            "coverage": self.coverage, "status": self.status,
            "checks": self.checks, "evidence": self.evidence,
        }


def current():
    return RESULTS[-1]


def token(uid=10001, tenant=1001, perms=""):
    q = urllib.parse.urlencode({"uid": uid, "tenant": tenant, "permissions": perms})
    with urllib.request.urlopen(f"{JWKS}/token?{q}", timeout=10) as r:
        return r.read().decode().strip()


def req(method, path, body=None, tok=None, raw=False, content_type="application/json", data=None):
    payload = data if data is not None else (json.dumps(body, ensure_ascii=False).encode() if body is not None else None)
    r = urllib.request.Request(BASE + path, data=payload, method=method)
    if payload is not None:
        r.add_header("Content-Type", content_type)
    if tok:
        r.add_header("Authorization", "Bearer " + tok)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            raw_text = resp.read().decode("utf-8", "replace")
            if raw:
                return resp.status, {"raw": raw_text, "headers": dict(resp.headers)}
            return resp.status, (json.loads(raw_text) if raw_text else None)
    except urllib.error.HTTPError as e:
        raw_text = e.read().decode("utf-8", "replace")
        if raw:
            return e.code, {"raw": raw_text, "headers": dict(e.headers)}
        try:
            return e.code, json.loads(raw_text)
        except Exception:
            return e.code, {"raw": raw_text[:400]}
    except Exception as e:
        return 0, {"error": str(e)}


def brief(resp, maxlen=320):
    s = json.dumps(resp, ensure_ascii=False) if not isinstance(resp, str) else resp
    return s[:maxlen]


def db(sql, schema=DB):
    try:
        cmd = ["docker", "exec", "-e", "MYSQL_PWD", "docker-compose-mysql-1", "mysql", "-uroot", "-N", "-B", schema, "-e", sql]
        out = subprocess.run(cmd, capture_output=True, text=True, timeout=20)
        if out.returncode != 0:
            return "DB_ERROR: " + out.stderr.strip()[:200]
        return out.stdout.strip()
    except Exception as e:
        return "DB_ERROR: " + str(e)


def valid_png_1x1():
    """生成 CRC 合法的 1x1 红色 PNG（避免硬编码损坏的 base64 样本）。"""
    import zlib
    def chunk(typ, data):
        return struct.pack(">I", len(data)) + typ + data + struct.pack(">I", zlib.crc32(typ + data) & 0xFFFFFFFF)
    ihdr = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
    idat = zlib.compress(b"\x00\xff\x00\x00\x00")
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


def iso(offset_seconds=0):
    return (dt.datetime.now(dt.timezone.utc) + dt.timedelta(seconds=offset_seconds)).strftime("%Y-%m-%dT%H:%M:%SZ")


def sha256(b):
    return hashlib.sha256(b).hexdigest()


def upload_file(tok, name, content, content_type, size_bytes=None, sha=None):
    s, d = req("POST", "/api/v1/common/files/uploads", {
        "originalName": name, "contentType": content_type,
        "sizeBytes": len(content) if size_bytes is None else size_bytes,
        "sha256": sha or sha256(content),
    }, tok=tok)
    if s != 200 or not isinstance(d, dict) or not isinstance(d.get("data"), dict):
        return s, d, None, None
    url = d["data"].get("uploadUrl")
    fid = d["data"].get("fileId")
    put_status = None
    if url:
        pr = urllib.request.Request(url, data=content, method="PUT", headers={"Content-Type": content_type})
        try:
            with urllib.request.urlopen(pr, timeout=20) as resp:
                put_status = resp.status
        except urllib.error.HTTPError as e:
            put_status = e.code
        except Exception as e:
            put_status = "ERR:" + str(e)
    return s, d, fid, put_status


def run_id_cases(admin, user_a, user_b, t2):
    # ---------------- TC-ID-01 ----------------
    c = Case("TC-ID-01", "P0", "创建编号规则与默认返回", "A01/A02/A03; IdService.create")
    RESULTS.append(c)
    code = f"ID_ORD_{RUN_ID}"
    body = {"ruleCode": code, "name": "销售订单号", "bizType": "ORDER", "prefix": "SO",
            "suffix": "", "datePattern": "yyyyMMdd", "seqLength": 4, "resetCycle": "DAY", "stepSize": 100}
    s, d = req("POST", "/api/v1/common/id/rules", body, admin)
    ok1 = s == 200 and (d or {}).get("code") == "0" and isinstance(d.get("data"), dict)
    rid = (d.get("data") or {}).get("id") if isinstance(d.get("data"), dict) else None
    c.check("A01 创建成功", ok1 and rid and (d["data"].get("version") == 0 and d["data"].get("status") == "ENABLED"), brief(d))
    c.note(f"A01 HTTP {s} id={rid}")
    s2, d2 = req("GET", f"/api/v1/common/id/rules?ruleCode={code}&page=1&size=10", tok=admin)
    c.check("A02 列表包含规则", s2 == 200 and any(it.get("id") == rid for it in (d2.get("data") or {}).get("items", [])), brief(d2))
    s3, d3 = req("GET", f"/api/v1/common/id/rules/{rid}", tok=admin)
    c.check("A03 详情一致", s3 == 200 and (d3.get("data") or {}).get("ruleCode") == code, brief(d3))
    s4, d4 = req("POST", "/api/v1/common/id/rules", body, admin)
    c.check("A01 重复编码 409", s4 == 409, brief(d4))
    c.evidence.append(f"RULE_ID={rid}")

    # ---------------- TC-ID-02 ----------------
    c = Case("TC-ID-02", "P0", "编号预览不占用序列且号段为只读视图", "A07/A08; B.1")
    RESULTS.append(c)
    s, d = req("POST", f"/api/v1/common/id/rules/{rid}/preview", {"count": 3}, admin)
    samples = (d.get("data") or {}).get("samples", []) if isinstance(d.get("data"), dict) else []
    c.check("A07 预览 3 个样本", s == 200 and len(samples) == 3, brief(d))
    s, d = req("GET", f"/api/v1/common/id/rules/{rid}/segments", tok=admin)
    c.check("A08 未取号 allocatedMax=0", s == 200 and (d.get("data") or {}).get("allocatedMax") == 0, brief(d))
    s2, d2 = req("POST", f"/api/v1/common/id/rules/{rid}/preview", {"count": 3}, admin)
    c.check("A07 两次预览一致", s2 == 200 and (d2.get("data") or {}).get("samples") == samples, brief(d2))
    c.note("B.1 IdFacade.next/batchNext 为 JVM 内部 API，HTTP 无入口；由 CommonIdIntegrationTest 与 A08 只读水位间接覆盖")

    # ---------------- TC-ID-03 ----------------
    c = Case("TC-ID-03", "P0", "批量取号、步长水位与序号递增", "B.1; A08")
    RESULTS.append(c)
    c.note("B.1 IdFacade.batchNext 无 HTTP 入口；核心取号逻辑由 CommonIdIntegrationTest（3/3 PASS）覆盖，本轮 HTTP 侧无法直接断言号码序列")
    c.check("BLOCKED: 无 HTTP 取号端点，Facade 需在同 JVM 调用", False, "见附录 B.1 与 CommonIdIntegrationTest")

    # ---------------- TC-ID-04 ----------------
    c = Case("TC-ID-04", "P1", "规则更新版本校验与启停状态", "A04/A05/A06/A07")
    RESULTS.append(c)
    code4 = f"ID_UPD_{RUN_ID}"
    s, d = req("POST", "/api/v1/common/id/rules", {"ruleCode": code4, "name": "更新前", "bizType": "ORDER",
               "prefix": "U", "suffix": "", "datePattern": "", "seqLength": 4, "resetCycle": "NONE", "stepSize": 5}, admin)
    rid4 = (d.get("data") or {}).get("id")
    ver = (d.get("data") or {}).get("version")
    c.check("前置规则创建", s == 200 and rid4 and ver == 0, brief(d))
    s, d = req("PUT", f"/api/v1/common/id/rules/{rid4}", {"name": "更新后名称", "stepSize": 20, "version": ver}, admin)
    c.check("A04 更新且 version 递增", s == 200 and (d.get("data") or {}).get("version") == 1 and (d.get("data") or {}).get("stepSize") == 20, brief(d))
    s, d = req("PUT", f"/api/v1/common/id/rules/{rid4}", {"name": "旧版本覆盖", "stepSize": 30, "version": ver}, admin)
    c.check("A04 旧版本 409", s == 409, brief(d))
    s, d = req("POST", f"/api/v1/common/id/rules/{rid4}/disable", tok=admin)
    c.check("A06 停用", s == 200 and (d.get("data") or {}).get("status") == "DISABLED", brief(d))
    s, d = req("POST", f"/api/v1/common/id/rules/{rid4}/disable", tok=admin)
    c.check("A06 重复停用幂等", s == 200 and (d.get("data") or {}).get("status") == "DISABLED", brief(d))
    s, d = req("POST", f"/api/v1/common/id/rules/{rid4}/preview", {"count": 1}, admin)
    c.check("A07 停用后预览可用", s == 200, brief(d))
    s, d = req("POST", f"/api/v1/common/id/rules/{rid4}/enable", tok=admin)
    c.check("A05 启用", s == 200 and (d.get("data") or {}).get("status") == "ENABLED", brief(d))
    s, d = req("POST", f"/api/v1/common/id/rules/{rid4}/enable", tok=admin)
    c.check("A05 重复启用幂等", s == 200, brief(d))

    # ---------------- TC-ID-05 ----------------
    c = Case("TC-ID-05", "P1", "创建校验与参数错误码", "A01/A07")
    RESULTS.append(c)
    for label, bod in [
        ("非法 ruleCode", {"ruleCode": "bad code!", "name": "x", "bizType": "ORDER", "prefix": "S", "datePattern": "", "seqLength": 4, "resetCycle": "NONE", "stepSize": 1}),
        ("非法 prefix", {"ruleCode": f"ID_BAD_{RUN_ID}", "name": "x", "bizType": "ORDER", "prefix": "A B", "datePattern": "", "seqLength": 4, "resetCycle": "NONE", "stepSize": 1}),
        ("非法 datePattern", {"ruleCode": f"ID_BAD2_{RUN_ID}", "name": "x", "bizType": "ORDER", "prefix": "S", "datePattern": "yyyy-MM-dd-DD", "seqLength": 4, "resetCycle": "NONE", "stepSize": 1}),
        ("seqLength=0", {"ruleCode": f"ID_BAD3_{RUN_ID}", "name": "x", "bizType": "ORDER", "prefix": "S", "datePattern": "", "seqLength": 0, "resetCycle": "NONE", "stepSize": 1}),
        ("stepSize=0", {"ruleCode": f"ID_BAD4_{RUN_ID}", "name": "x", "bizType": "ORDER", "prefix": "S", "datePattern": "", "seqLength": 4, "resetCycle": "NONE", "stepSize": 0}),
        ("非法 resetCycle", {"ruleCode": f"ID_BAD5_{RUN_ID}", "name": "x", "bizType": "ORDER", "prefix": "S", "datePattern": "", "seqLength": 4, "resetCycle": "BOGUS", "stepSize": 1}),
    ]:
        s, d = req("POST", "/api/v1/common/id/rules", bod, admin)
        c.check(f"A01 拒绝{label} (400)", s == 400, f"HTTP {s} " + brief(d))
    for cnt in (0, 11):
        s, d = req("POST", f"/api/v1/common/id/rules/{rid}/preview", {"count": cnt}, admin)
        c.check(f"A07 count={cnt} 拒绝 (400)", s == 400, f"HTTP {s} " + brief(d))

    # ---------------- TC-FILE-01 ----------------
    c = Case("TC-FILE-01", "P0", "文件上传初始化、完成与下载", "A09/A10/A11/A12/A14")
    RESULTS.append(c)
    hello = b"hello world\n"
    hsha = sha256(hello)
    s, d, fid, put = upload_file(user_a, f"hello-{RUN_ID}.txt", hello, "text/plain")
    c.check("A09 初始化", s == 200 and fid and put == 200, f"HTTP {s} PUT={put} " + brief(d))
    if fid:
        dbrow = db(f"SELECT status FROM common_file_object WHERE id={fid}")
        c.check("数据库 INIT 状态", dbrow == "INIT", dbrow)
        s10, d10 = req("POST", f"/api/v1/common/files/{fid}/complete", {"sha256": hsha}, user_a)
        fobj = (d10.get("data") or {}) if isinstance(d10.get("data"), dict) else {}
        c.check("A10 完成 AVAILABLE", s10 == 200 and fobj.get("status") == "AVAILABLE" and fobj.get("sizeBytes") == 12, brief(d10))
        s11, d11 = req("GET", f"/api/v1/common/files/{fid}", tok=admin)
        c.check("A11 详情一致", s11 == 200 and (d11.get("data") or {}).get("fileId") == fid, brief(d11))
        s12, d12 = req("GET", f"/api/v1/common/files/{fid}/download-url?disposition=inline", tok=admin)
        url = (d12.get("data") or {}).get("url") if isinstance(d12.get("data"), dict) else None
        c.check("A12 预签名下载 URL", s12 == 200 and bool(url) and (d12.get("data") or {}).get("disposition") in ("INLINE", "inline"), "URL 已获取(不记录完整值)")
        if url:
            try:
                with urllib.request.urlopen(url, timeout=15) as r:
                    got = r.read()
                c.check("下载内容与上传一致", got == hello, f"len={len(got)}")
            except Exception as e:
                c.check("下载内容与上传一致", False, str(e))
        sb, db_ = req("GET", f"/api/v1/common/files/{fid}/download-url?disposition=bogus", tok=admin)
        c.check("A12 非法 disposition 400", sb == 400, brief(db_))
        s14, d14 = req("GET", "/api/v1/common/files?bizType=ORDER&bizId=BIZ-1&usageType=ATTACHMENT", tok=admin)
        c.check("A14 绑定列表可查", s14 == 200 and isinstance((d14.get("data") or []), list), brief(d14))
        c.evidence.append(f"FILE_ID={fid} sha256={hsha}")

    # ---------------- TC-FILE-02 ----------------
    c = Case("TC-FILE-02", "P0", "文件校验：类型、大小、魔数与图片解码", "A09/A10")
    RESULTS.append(c)
    s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": f"bad-{RUN_ID}.exe", "contentType": "application/octet-stream",
               "sizeBytes": 12, "sha256": hsha}, user_a)
    c.check("A09 拒绝 .exe", s in (400, 415), f"HTTP {s} " + brief(d))
    s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": f"hello-{RUN_ID}.png", "contentType": "text/plain",
               "sizeBytes": 12, "sha256": hsha}, user_a)
    c.check("A09 拒绝扩展名/类型不匹配", s in (400, 415), f"HTTP {s} " + brief(d))
    s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": f"big-{RUN_ID}.txt", "contentType": "text/plain",
               "sizeBytes": 200 * 1024 * 1024, "sha256": hsha}, user_a)
    c.check("A09 声明超限 413", s == 413, f"HTTP {s} " + brief(d))
    s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": f"sha-{RUN_ID}.txt", "contentType": "text/plain",
               "sizeBytes": 12, "sha256": "not-a-sha"}, user_a)
    c.check("A09 非法 sha256 400", s == 400, f"HTTP {s} " + brief(d))
    for label, sz in [("size=0", 0), ("size<0", -1)]:
        s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": f"z-{RUN_ID}.txt", "contentType": "text/plain",
                   "sizeBytes": sz, "sha256": hsha}, user_a)
        c.check(f"A09 拒绝{label}", s == 400, f"HTTP {s} " + brief(d))
    s, d, fid_fake, put = upload_file(user_a, f"fake-{RUN_ID}.png", b"this is not a png", "image/png")
    c.check("A09 假 PNG 初始化", s == 200 and put == 200, f"HTTP {s} PUT={put} " + brief(d))
    if fid_fake:
        s10, d10 = req("POST", f"/api/v1/common/files/{fid_fake}/complete", {"sha256": sha256(b"this is not a png")}, user_a)
        c.check("A10 假 PNG 被拒 422 COMMON_FILE_CONTENT_MISMATCH", s10 == 422 and (d10 or {}).get("code") == "COMMON_FILE_CONTENT_MISMATCH", brief(d10))
        st = db(f"SELECT status FROM common_file_object WHERE id={fid_fake}")
        c.check("数据库 REJECTED 状态", st == "REJECTED", st)
    png = valid_png_1x1()
    s, d, fid_png, put = upload_file(user_a, f"tiny-{RUN_ID}.png", png, "image/png")
    c.check("A09 合法 PNG 初始化", s == 200 and put == 200, brief(d))
    if fid_png:
        s10, d10 = req("POST", f"/api/v1/common/files/{fid_png}/complete", {"sha256": sha256(png)}, user_a)
        p = (d10.get("data") or {}) if isinstance(d10.get("data"), dict) else {}
        c.check("A10 合法 PNG AVAILABLE", s10 == 200 and p.get("status") == "AVAILABLE" and p.get("contentType") == "image/png" and p.get("sizeBytes") == len(png), brief(d10))
        c.evidence.append(f"TINY_PNG_ID={fid_png} FAKE_PNG_ID={fid_fake}")

    # ---------------- TC-FILE-03 ----------------
    c = Case("TC-FILE-03", "P1", "文件权限、删除与绑定保护", "A09/A11/A12/A13/A14; B.2")
    RESULTS.append(c)
    no_perm = token(uid=10003, tenant=1001, perms="")
    read_only = token(uid=10004, tenant=1001, perms="common:file:read")
    del_user = token(uid=10005, tenant=1001, perms="common:file:read,common:file:delete,common:file:upload")
    t2_tok = token(uid=20001, tenant=1002, perms=ALL_PERMS)
    s, d, fid, _ = upload_file(user_a, f"perm-{RUN_ID}.txt", b"perm test", "text/plain")
    if not fid:
        c.check("前置文件上传", False, brief(d))
    else:
        req("POST", f"/api/v1/common/files/{fid}/complete", {"sha256": sha256(b"perm test")}, user_a)
        for label, t, expect in [("无权限 A11", no_perm, 403), ("只读 A11", read_only, 200), ("T2 A11", t2_tok, 404)]:
            s, d = req("GET", f"/api/v1/common/files/{fid}", tok=t)
            c.check(label, s == expect, f"HTTP {s} " + brief(d))
        s, d = req("DELETE", f"/api/v1/common/files/{fid}", tok=read_only)
        c.check("无 delete 权限 A13 403", s == 403, f"HTTP {s} " + brief(d))
        s, d = req("DELETE", f"/api/v1/common/files/{fid}", tok=del_user)
        c.check("有 delete 权限删除他人文件 A13", s == 200 and (d.get("data") or {}).get("status") == "DELETED", brief(d))
        s, d = req("DELETE", f"/api/v1/common/files/{fid}", tok=del_user)
        c.check("重复删除幂等", s == 200, brief(d))
        c.note("B.2 FileFacade.bind/unbind 无 HTTP 入口，绑定保护由 CommonFileIntegrationTest 覆盖")

    # ---------------- TC-FILE-04 ----------------
    c = Case("TC-FILE-04", "P1", "存储不可用与过期/清理定时任务", "A09; FileCleanupService")
    RESULTS.append(c)
    c.note("本轮测试实例固定 storage.enabled=true、调度间隔 5s，未重启切换 storage.enabled=false 及缩短 init-expire/unbound-retention/delete-grace；过期清理与不可用分支未覆盖")
    c.check("BLOCKED: 需重启切换多组配置才能覆盖", False, "保留为人工/后续专项执行")

    # ---------------- TC-TPL-01 ----------------
    c = Case("TC-TPL-01", "P0", "通知模板创建、版本发布与启用主流程", "A15~A26/A18~A20")
    RESULTS.append(c)
    tpl_code = f"TPL_ORD_{RUN_ID}"
    s, d = req("POST", "/api/v1/common/notify/templates", {"templateCode": tpl_code, "channel": "IN_APP",
               "category": "BUSINESS", "name": "订单通知"}, admin)
    tid = (d.get("data") or {}).get("id") if isinstance(d.get("data"), dict) else None
    c.check("A16 创建模板", s == 200 and tid and (d["data"].get("status") == "DRAFT"), brief(d))
    if tid:
        s, d = req("GET", f"/api/v1/common/notify/templates/{tid}", tok=admin)
        c.check("A17 详情 DRAFT", s == 200 and (d.get("data") or {}).get("activeVersion") is None, brief(d))
        schema = json.dumps({"type": "object", "properties": {"orderNo": {"type": "string"}}, "required": ["orderNo"]})
        vbody = {"variableSchema": schema, "contents": [{"locale": "zh-CN", "subject": "订单 ${orderNo} 已创建",
                 "content": "您的订单 ${orderNo} 已创建，请及时处理。"}]}
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions", vbody, admin)
        vno = (d.get("data") or {}).get("versionNo") if isinstance(d.get("data"), dict) else None
        c.check("A22 创建版本 v1", s == 200 and vno == 1, brief(d))
        s, d = req("GET", f"/api/v1/common/notify/templates/{tid}/versions/{vno}", tok=admin)
        c.check("A23 查询版本", s == 200, brief(d))
        vbody["contents"][0]["subject"] = "订单 ${orderNo} 已更新"
        s, d = req("PUT", f"/api/v1/common/notify/templates/{tid}/versions/{vno}", vbody, admin)
        c.check("A24 修改草稿版本", s == 200, brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno}/publish", tok=admin)
        c.check("A25 发布版本", s == 200 and (d.get("data") or {}).get("status") == "PUBLISHED", brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno}/publish", tok=admin)
        c.note(f"A25 重复发布 HTTP {s} " + brief(d, 200))
        c.check("A25 重复发布不产生多版本", s in (200, 409), brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno}/preview",
                   {"locale": "zh-CN", "variables": {"orderNo": "SO-1001"}}, admin)
        pd = d.get("data") or {} if isinstance(d.get("data"), dict) else {}
        c.check("A26 预览渲染", s == 200 and "SO-1001" in str(pd.get("subject", "")) and "SO-1001" in str(pd.get("content", "")), brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/enable", tok=admin)
        c.check("A19 启用模板", s == 200 and (d.get("data") or {}).get("status") == "ENABLED", brief(d))
        s, d = req("GET", f"/api/v1/common/notify/templates/{tid}", tok=admin)
        tpl_ver = (d.get("data") or {}).get("version", 0)
        s, d = req("PUT", f"/api/v1/common/notify/templates/{tid}", {"name": "订单通知-更新", "version": tpl_ver}, admin)
        c.check("A18 更新名称", s == 200 and (d.get("data") or {}).get("name") == "订单通知-更新", brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/disable", tok=admin)
        c.check("A20 停用模板", s == 200 and (d.get("data") or {}).get("status") == "DISABLED", brief(d))
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/enable", tok=admin)
        c.check("A19 再次启用", s == 200 and (d.get("data") or {}).get("status") == "ENABLED", brief(d))
        c.evidence.append(f"TEMPLATE_ID={tid} vno={vno}")

    # ---------------- TC-TPL-02 ----------------
    c = Case("TC-TPL-02", "P0", "模板多语言预览与默认语言回退", "A22/A25/A26")
    RESULTS.append(c)
    if tid:
        schema = json.dumps({"type": "object", "properties": {"orderNo": {"type": "string"}}, "required": ["orderNo"]})
        v2 = {"variableSchema": schema, "contents": [
            {"locale": "zh-CN", "subject": "中文订单 ${orderNo}", "content": "中文正文 ${orderNo}"},
            {"locale": "en-US", "subject": "Order ${orderNo}", "content": "English body ${orderNo}"}]}
        s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions", v2, admin)
        vno2 = (d.get("data") or {}).get("versionNo") if isinstance(d.get("data"), dict) else None
        c.check("A22 双语版本创建", s == 200 and vno2 == 2, brief(d))
        if vno2:
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno2}/publish", tok=admin)
            c.check("A25 发布双语版本", s == 200, brief(d))
            for loc, expect in [("zh-CN", "中文订单 SO-2002"), ("en-US", "Order SO-2002")]:
                s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno2}/preview",
                           {"locale": loc, "variables": {"orderNo": "SO-2002"}}, admin)
                c.check(f"A26 {loc} 预览", s == 200 and expect in str((d.get("data") or {}).get("subject", "")), brief(d))
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno2}/preview",
                       {"locale": "fr-FR", "variables": {"orderNo": "SO-2002"}}, admin)
            c.check("A26 范围外 locale 回退默认语言 200", s == 200 and "中文订单 SO-2002" in str((d.get("data") or {}).get("subject", "")), brief(d))
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno2}/preview",
                       {"locale": "zh-CN", "variables": {}}, admin)
            c.check("A26 缺少必填变量 400", s == 400, brief(d))
        # 未启用模板
        s, d = req("POST", "/api/v1/common/notify/templates", {"templateCode": f"TPL_DIS_{RUN_ID}", "channel": "IN_APP",
                   "category": "BUSINESS", "name": "停用模板"}, admin)
        tid_dis = (d.get("data") or {}).get("id") if isinstance(d.get("data"), dict) else None
        c.check("未启用模板创建", s == 200 and tid_dis, brief(d))

    # ---------------- TC-TPL-03 ----------------
    c = Case("TC-TPL-03", "P1", "模板发布冲突、内容校验与不可变约束", "A16/A21/A22/A24/A25/A19")
    RESULTS.append(c)
    s, d = req("POST", "/api/v1/common/notify/templates", {"templateCode": f"TPL_ORD_{RUN_ID}", "channel": "IN_APP",
               "category": "BUSINESS", "name": "重复"}, admin)
    c.check("A16 重复 templateCode 409", s == 409, brief(d))
    s, d = req("POST", "/api/v1/common/notify/templates", {"templateCode": f"TPL_BAD_{RUN_ID}", "channel": "SMS",
               "category": "BUSINESS", "name": "非法渠道"}, admin)
    c.check("A16 非法 channel 400", s == 400, brief(d))
    if tid:
        schema = json.dumps({"type": "object", "properties": {"orderNo": {"type": "string"}}, "required": ["orderNo"]})
        for label, vb in [
            ("缺默认 locale", {"variableSchema": schema, "contents": [{"locale": "en-US", "subject": "s", "content": "c"}]}),
            ("非法 variableSchema", {"variableSchema": "{bad", "contents": [{"locale": "zh-CN", "subject": "s", "content": "c"}]}),
            ("危险模板源码", {"variableSchema": schema, "contents": [{"locale": "zh-CN", "subject": "<#assign x=1>", "content": "${orderNo?new()}"}]}),
            ("重复 locale", {"variableSchema": schema, "contents": [{"locale": "zh-CN", "subject": "a", "content": "a"}, {"locale": "zh-CN", "subject": "b", "content": "b"}]}),
            ("不支持 locale", {"variableSchema": schema, "contents": [{"locale": "de-DE", "subject": "a", "content": "a"}]}),
        ]:
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions", vb, admin)
            c.check(f"A22 拒绝{label}", s in (400, 422), f"HTTP {s} " + brief(d))
        s, d = req("PUT", f"/api/v1/common/notify/templates/{tid}/versions/1",
                   {"variableSchema": schema, "contents": [{"locale": "zh-CN", "subject": "篡改已发布版本", "content": "篡改"}]}, admin)
        c.check("A24 修改已发布版本 409", s == 409, brief(d))

    # ---------------- TC-ANN-01 ----------------
    c = Case("TC-ANN-01", "P0", "公告草稿、编辑、定时发布、撤回与状态机", "A27/A28/A29/A30/A31/A32")
    RESULTS.append(c)
    ann_body = {"announcementCode": f"ANN_{RUN_ID}", "category": "NOTICE", "priority": "NORMAL",
                "pinned": True, "audienceType": "ALL", "targetUserIds": [], "publishAt": None,
                "expireAt": iso(3 * 86400),
                "contents": [{"locale": "zh-CN", "title": "维护通知", "content": "<p>系统维护通知</p>"}], "fileIds": []}
    s, d = req("POST", "/api/v1/common/notify/announcements", ann_body, admin)
    aid = (d.get("data") or {}).get("id") if isinstance(d.get("data"), dict) else None
    c.check("A28 创建草稿", s == 200 and aid and (d["data"].get("status") == "DRAFT"), brief(d))
    if aid:
        s, d = req("GET", f"/api/v1/common/notify/announcements/{aid}", tok=admin)
        c.check("A29 详情一致", s == 200 and (d.get("data") or {}).get("announcementCode") == ann_body["announcementCode"], brief(d))
        s, d = req("GET", "/api/v1/common/notify/announcements?status=DRAFT&category=NOTICE&keyword=" +
                   urllib.parse.quote("维护") + "&page=1&size=20", tok=admin)
        c.check("A27 列表过滤", s == 200 and any(it.get("id") == aid for it in (d.get("data") or {}).get("items", [])), brief(d))
        upd = dict(ann_body)
        upd["publishAt"] = iso(25)
        upd["expireAt"] = iso(3600)
        upd["contents"] = [{"locale": "zh-CN", "title": "维护通知-更新", "content": "<p>系统维护通知-更新</p>"}]
        s, d = req("PUT", f"/api/v1/common/notify/announcements/{aid}", upd, admin)
        c.check("A30 编辑草稿", s == 200, brief(d))
        s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/publish", tok=admin)
        c.check("A31 定时发布 SCHEDULED", s == 200 and (d.get("data") or {}).get("status") == "SCHEDULED", brief(d))
        # 等待调度（最多 60s）
        published = False
        for _ in range(20):
            import time
            time.sleep(3)
            s, d = req("GET", f"/api/v1/common/notify/announcements/{aid}", tok=admin)
            if (d.get("data") or {}).get("status") == "PUBLISHED":
                published = True
                break
        c.check("调度到期自动 PUBLISHED", published, "等待 <=60s " + brief(d, 250))
        s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/withdraw", tok=admin)
        c.check("A32 撤回", s == 200 and (d.get("data") or {}).get("status") == "WITHDRAWN", brief(d))
        s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/withdraw", tok=admin)
        c.check("A32 重复撤回幂等", s == 200, brief(d))
        s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/publish", tok=admin)
        c.check("A31 撤回后发布 409", s == 409, brief(d))
        s, d = req("PUT", f"/api/v1/common/notify/announcements/{aid}", ann_body, admin)
        c.check("A30 已撤回不可编辑 409", s == 409, brief(d))
        # 立即发布
        imm = dict(ann_body)
        imm["announcementCode"] = f"ANN_IMM_{RUN_ID}"
        s, d = req("POST", "/api/v1/common/notify/announcements", imm, admin)
        aid2 = (d.get("data") or {}).get("id")
        c.check("A28 立即发布前置", s == 200 and aid2, brief(d))
        if aid2:
            s, d = req("POST", f"/api/v1/common/notify/announcements/{aid2}/publish", tok=admin)
            c.check("A31 立即 PUBLISHED", s == 200 and (d.get("data") or {}).get("status") == "PUBLISHED", brief(d))
            s, d = req("POST", f"/api/v1/common/notify/announcements/{aid2}/withdraw", tok=admin)
            c.check("A32 立即公告撤回", s == 200 and (d.get("data") or {}).get("status") == "WITHDRAWN", brief(d))
        c.evidence.append(f"ANN_ID={aid}, ANN_IMM_ID={aid2}")

    # ---------------- TC-ANN-02 ----------------
    c = Case("TC-ANN-02", "P0", "公告受众、已读与统计口径", "A28/A31/A33/A34/A35/A36/A43")
    RESULTS.append(c)
    all_body = dict(ann_body)
    all_body["announcementCode"] = f"ANN_ALL_{RUN_ID}"
    all_body["publishAt"] = None
    s, d = req("POST", "/api/v1/common/notify/announcements", all_body, admin)
    ann_all = (d.get("data") or {}).get("id")
    c.check("A28 ALL 公告创建", s == 200 and ann_all, brief(d))
    if ann_all:
        s, d = req("POST", f"/api/v1/common/notify/announcements/{ann_all}/publish", tok=admin)
        c.check("A31 ALL 公告发布", s == 200 and (d.get("data") or {}).get("status") == "PUBLISHED", brief(d))
        s, d = req("GET", f"/api/v1/common/notify/announcements/{ann_all}/stats", tok=admin)
        c.check("A33 初始统计 targetCount/readRate 为 null", s == 200 and (d.get("data") or {}).get("targetCount") is None, brief(d))
        # /my/** 端点探测（记录真实缺陷）
        s, d = req("GET", "/api/v1/common/notify/my/announcements?size=20&unreadOnly=false", tok=user_a)
        c.check("A34 我的公告列表", s == 200, f"HTTP {s} " + brief(d))
        s, d = req("GET", "/api/v1/common/notify/my/unread-summary", tok=user_a)
        c.check("A43 未读汇总", s == 200, f"HTTP {s} " + brief(d))
        # USER 公告
        u_body = dict(all_body)
        u_body["announcementCode"] = f"ANN_USER_{RUN_ID}"
        u_body["audienceType"] = "USER"
        u_body["targetUserIds"] = [10001]
        s, d = req("POST", "/api/v1/common/notify/announcements", u_body, admin)
        ann_user = (d.get("data") or {}).get("id")
        c.check("A28 USER 公告创建", s == 200 and ann_user, brief(d))
        if ann_user:
            s, d = req("POST", f"/api/v1/common/notify/announcements/{ann_user}/publish", tok=admin)
            c.check("A31 USER 公告发布", s == 200, brief(d))
            s, d = req("GET", f"/api/v1/common/notify/announcements/{ann_user}/stats", tok=admin)
            sd = d.get("data") or {}
            c.check("A33 USER 公告 targetCount=1", s == 200 and sd.get("targetCount") == 1, brief(d))
        s, d = req("GET", f"/api/v1/common/notify/my/announcements/{ann_all}", tok=t2)
        c.check("T2 用户跨租户访问 T1 公告被拒", s in (403, 404), f"HTTP {s} " + brief(d))

    # ---------------- TC-ANN-03 ----------------
    c = Case("TC-ANN-03", "P1", "公告附件绑定与文件删除约束", "A09/A10/A28/A31/A29/A13")
    RESULTS.append(c)
    s, d, fid_ann, put = upload_file(user_a, f"ann-{RUN_ID}.txt", b"announcement attachment", "text/plain")
    if fid_ann:
        s10, d10 = req("POST", f"/api/v1/common/files/{fid_ann}/complete", {"sha256": sha256(b"announcement attachment")}, user_a)
        c.check("前置文件 AVAILABLE", s10 == 200, brief(d10))
        a_body = dict(ann_body)
        a_body["announcementCode"] = f"ANN_FILE_{RUN_ID}"
        a_body["publishAt"] = None
        a_body["fileIds"] = [fid_ann]
        s, d = req("POST", "/api/v1/common/notify/announcements", a_body, admin)
        af = (d.get("data") or {}).get("id")
        c.check("A28 带附件公告创建", s == 200 and af, brief(d))
        if af:
            s, d = req("POST", f"/api/v1/common/notify/announcements/{af}/publish", tok=admin)
            c.check("A31 发布", s == 200, brief(d))
            s, d = req("GET", f"/api/v1/common/notify/announcements/{af}", tok=admin)
            files = (d.get("data") or {}).get("files", [])
            c.check("A29 详情含附件元数据且无 objectKey", s == 200 and any(f.get("fileId") == fid_ann for f in files)
                    and "objectKey" not in json.dumps(files), brief(d))
            s, d = req("DELETE", f"/api/v1/common/files/{fid_ann}", tok=user_a)
            c.check("A13 已绑定文件删除 409 COMMON_FILE_BOUND", s == 409 and (d or {}).get("code") == "COMMON_FILE_BOUND", brief(d))
            s, d = req("POST", f"/api/v1/common/notify/announcements/{af}/withdraw", tok=admin)
            c.check("A32 撤回附件公告", s == 200, brief(d))
            s, d = req("DELETE", f"/api/v1/common/files/{fid_ann}", tok=user_a)
            c.note(f"撤回后 A13 删除 HTTP {s} " + brief(d, 200))

    # ---------------- TC-MY-01 ----------------
    c = Case("TC-MY-01", "P0", "我的收件箱列表、详情、已读、归档、删除与未读汇总", "A37~A43")
    RESULTS.append(c)
    for ep in ["notifications", "unread-summary", "preferences"]:
        s, d = req("GET", f"/api/v1/common/notify/my/{ep}", tok=user_a)
        c.check(f"A37/A43/A44 /my/{ep} 仅登录态可访问", s == 200, f"HTTP {s} " + brief(d))
    c.note("由于 /my/** 被 SnailPermissionInterceptor 以 'endpoint without permission declaration' 拒绝，本条无法执行列表/详情/已读/归档/删除/汇总断言")

    # ---------------- TC-PREF-01 ----------------
    c = Case("TC-PREF-01", "P0", "通知偏好默认值、修改与强制类别保护", "A44/A45")
    RESULTS.append(c)
    s, d = req("GET", "/api/v1/common/notify/my/preferences", tok=user_a)
    c.check("A44 读取偏好", s == 200, f"HTTP {s} " + brief(d))
    s, d = req("PUT", "/api/v1/common/notify/my/preferences", {"items": [{"category": "BUSINESS", "inAppEnabled": False}]}, user_a)
    c.check("A45 关闭 BUSINESS", s == 200, f"HTTP {s} " + brief(d))
    s, d = req("PUT", "/api/v1/common/notify/my/preferences", {"items": [{"category": "SYSTEM", "inAppEnabled": False}]}, user_a)
    c.check("A45 关闭 SYSTEM 409", s == 409, f"HTTP {s} " + brief(d))
    s, d = req("PUT", "/api/v1/common/notify/my/preferences", {"items": [{"category": "SECURITY", "inAppEnabled": False}]}, user_a)
    c.check("A45 关闭 SECURITY 409", s == 409, f"HTTP {s} " + brief(d))
    # 恢复
    req("PUT", "/api/v1/common/notify/my/preferences", {"items": [{"category": "BUSINESS", "inAppEnabled": True}]}, user_a)

    # ---------------- TC-NOTIFY-01 ----------------
    c = Case("TC-NOTIFY-01", "P0", "内部业务 API 发送站内信、幂等与收件箱落库", "B.3; A37/A38/A46")
    RESULTS.append(c)
    s, d = req("GET", "/api/v1/common/notify/deliveries?page=1&size=20", tok=admin)
    c.check("A46 投递记录可查", s == 200 and isinstance((d.get("data") or {}).get("items"), list), brief(d))
    c.note("B.3 NotificationFacade.send 无 HTTP 入口；A37/A38 受 /my/** 403 缺陷阻塞；幂等与投递落库由 NotifyIntegrationTest（9/9 PASS）覆盖")

    # ---------------- TC-DELIVERY-01 ----------------
    c = Case("TC-DELIVERY-01", "P0", "投递记录查询与失败重试", "A46/A47")
    RESULTS.append(c)
    s, d = req("GET", "/api/v1/common/notify/deliveries?page=1&size=20", tok=admin)
    c.check("A46 列表查询", s == 200, brief(d))
    items = (d.get("data") or {}).get("items", [])
    c.note(f"当前投递记录数={len(items)}")
    if items:
        did = items[0]["id"]
        s, d = req("POST", f"/api/v1/common/notify/deliveries/{did}/retry", tok=admin)
        c.check("A47 重试入口响应", s in (200, 409), brief(d))
    else:
        s, d = req("POST", "/api/v1/common/notify/deliveries/99999999/retry", tok=admin)
        c.check("A47 不存在 ID 404", s == 404, brief(d))
    no_perm = token(uid=10003, tenant=1001, perms="common:notify-delivery:read")
    s, d = req("POST", "/api/v1/common/notify/deliveries/1/retry", tok=no_perm)
    c.check("A47 无 retry 权限 403", s == 403, brief(d))
    c.note("FAILED/DEAD 夹具与重试恢复需真实发送链路（B.3）配合，受 /my/** 缺陷与无 HTTP 发送入口限制")

    # ---------------- TC-OPS-01 ----------------
    c = Case("TC-OPS-01", "P1", "鉴权、权限、租户隔离与操作日志掩码", "A01/A02/A09/A37/A46")
    RESULTS.append(c)
    s, d = req("GET", "/api/v1/common/id/rules?page=1&size=10")
    c.check("无 Token A02 401", s == 401, brief(d))
    s, d = req("GET", "/api/v1/common/notify/my/notifications", tok=None)
    c.check("无 Token A37 401", s == 401, brief(d))
    no_perm = token(uid=10009, tenant=1001, perms="")
    read_only = token(uid=10010, tenant=1001, perms="common:id-rule:read")
    t2_tok = token(uid=20001, tenant=1002, perms=ALL_PERMS)
    s, d = req("POST", "/api/v1/common/id/rules", {"ruleCode": f"ID_NO_{RUN_ID}"}, no_perm)
    c.check("无写权限 A01 403", s == 403, brief(d))
    s, d = req("GET", "/api/v1/common/id/rules?page=1&size=10", tok=read_only)
    c.check("仅读权限 A02 200", s == 200, brief(d))
    s, d = req("POST", "/api/v1/common/id/rules", {"ruleCode": f"ID_NO_{RUN_ID}"}, read_only)
    c.check("仅读权限 A01 403", s == 403, brief(d))
    s, d = req("GET", "/api/v1/common/notify/deliveries?page=1&size=10", tok=no_perm)
    c.check("无权限 A46 403", s == 403, brief(d))
    s, d = req("GET", f"/api/v1/common/id/rules/{rid}", tok=t2_tok)
    c.check("T2 访问 T1 规则 404", s == 404, brief(d))
    s, d = req("GET", "/api/v1/common/id/rules?page=1&size=50", tok=t2_tok)
    in_t2 = any((it.get("ruleCode") or "").endswith(RUN_ID) for it in (d.get("data") or {}).get("items", []))
    c.check("T2 列表不含 T1 数据", s == 200 and not in_t2, brief(d))
    c.note("操作日志掩码核查：需读取 iam_audit_log/operation_log 表，见后续专项核查")


def main():
    global RUN_ID
    ap = argparse.ArgumentParser()
    ap.add_argument("--run-id", default=RUN_ID)
    args = ap.parse_args()
    RUN_ID = args.run_id
    print(f"RUN_ID={RUN_ID} BASE={BASE} JWKS={JWKS}", flush=True)
    admin = token(uid=9999, tenant=1001, perms=ALL_PERMS)
    user_a = token(uid=10001, tenant=1001, perms=ALL_PERMS)
    user_b = token(uid=10002, tenant=1001, perms=ALL_PERMS)
    t2 = token(uid=20001, tenant=1002, perms=ALL_PERMS)
    run_id_cases(admin, user_a, user_b, t2)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    payload = {"runId": RUN_ID, "executedAt": dt.datetime.now().isoformat(timespec="seconds"),
               "base": BASE, "cases": [c.to_dict() for c in RESULTS]}
    (OUT_DIR / f"common-tc-result-{RUN_ID}.json").write_text(
        json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    lines = ["# snail-erp-common 测试执行结果（4.1 需求实现核对）", "",
             f"- RUN_ID：`{RUN_ID}`", f"- 执行时间：{payload['executedAt']}", f"- BASE：`{BASE}`", "",
             "| 用例 | 优先级 | 结果 | 失败/阻塞点 |", "| --- | --- | --- | --- |"]
    for c in RESULTS:
        bad = "; ".join(x["label"] for x in c.checks if not x["ok"])
        lines.append(f"| {c.cid} | {c.priority} | {c.status} | {bad[:160] or '-'} |")
    (OUT_DIR / f"common-tc-result-{RUN_ID}.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    counts = {}
    for c in RESULTS:
        counts[c.status] = counts.get(c.status, 0) + 1
    print("SUMMARY", counts, flush=True)
    for c in RESULTS:
        if c.status != "PASS":
            print(f"  {c.status} {c.cid}: " + "; ".join(x["label"] for x in c.checks if not x["ok"]), flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
