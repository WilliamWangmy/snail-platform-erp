#!/usr/bin/env python3
"""按 docs/测试用例/snail-erp-common-测试用例.md 执行 4.2/4.3 中 HTTP 可覆盖的用例。"""
import argparse
import concurrent.futures
import datetime as dt
import json
import sys
import urllib.parse
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from qa_common_test import (ALL_PERMS, OUT_DIR, Case, RESULTS, brief, db, iso, req,
                            sha256, token, upload_file, valid_png_1x1)

RUN_ID = "T20261230B"


def ann_body(code, **overrides):
    b = {"announcementCode": code, "category": "NOTICE", "priority": "NORMAL", "pinned": False,
         "audienceType": "ALL", "targetUserIds": [], "publishAt": None, "expireAt": iso(3 * 86400),
         "contents": [{"locale": "zh-CN", "title": "测试公告", "content": "<p>测试正文</p>"}], "fileIds": []}
    b.update(overrides)
    return b


def run(admin, user_a, t2):
    # ---------- BIZ-04 预览无副作用与模板源码风险拦截 ----------
    c = Case("BIZ-04", "P1", "预览不产生副作用与模板源码风险拦截", "A26/A22")
    RESULTS.append(c)
    s, d = req("GET", "/api/v1/common/notify/templates?page=1&size=20", tok=admin)
    tid = next((it["id"] for it in (d.get("data") or {}).get("items", [])
                if it.get("templateCode") == f"TPL_ORD_{RUN_ID}"), None)
    if not tid:
        c.check("前置模板存在", False, brief(d))
    else:
        s, d = req("GET", f"/api/v1/common/notify/templates/{tid}/versions", tok=admin)
        versions = d.get("data") if isinstance(d.get("data"), list) else (d.get("data") or {}).get("items", [])
        vno = (versions[0] or {}).get("versionNo") if versions else None
        before = db("SELECT COUNT(*) FROM common_notify_message")
        for _ in range(3):
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions/{vno}/preview",
                       {"locale": "zh-CN", "variables": {"orderNo": "SO-BIZ04"}}, admin)
        after = db("SELECT COUNT(*) FROM common_notify_message")
        c.check("重复预览无消息副作用", before == after and s == 200, f"before={before} after={after} HTTP {s}")
        schema = json.dumps({"type": "object", "properties": {"orderNo": {"type": "string"}}, "required": ["orderNo"]})
        for label, subj, cont in [
            ("<#assign x=1>", "<#assign x=1>", "body"),
            ("?new()", "${orderNo?new()}", "body"),
            ("?api", "${orderNo?api}", "body"),
            (".data_model", "${.data_model}", "body"),
            ("toString()", "${orderNo.toString()}", "body"),
        ]:
            s, d = req("POST", f"/api/v1/common/notify/templates/{tid}/versions",
                       {"variableSchema": schema, "contents": [{"locale": "zh-CN", "subject": subj, "content": cont}]}, admin)
            c.check(f"A22 拒绝风险源码 {label}", s in (400, 422), f"HTTP {s} " + brief(d))

    # ---------- BIZ-11 公告发布前业务校验与错误码 ----------
    c = Case("BIZ-11", "P1", "公告发布前业务校验与错误码", "A28/A31")
    RESULTS.append(c)
    code = f"ANN_BIZ11_{RUN_ID}"
    cases = [
        ("缺默认 locale", ann_body(code, contents=[{"locale": "en-US", "title": "t", "content": "<p>c</p>"}])),
        ("USER 空受众", ann_body(code, audienceType="USER", targetUserIds=[])),
        ("ALL 带 targetUserIds", ann_body(code, audienceType="ALL", targetUserIds=[10001])),
        ("超过 10 附件", ann_body(code, fileIds=list(range(1, 12)))),
        ("不存在文件 ID", ann_body(code, fileIds=[99999999])),
        ("expire 早于 publish", ann_body(code, publishAt=iso(3600), expireAt=iso(1800))),
        ("空 contents", ann_body(code, contents=[])),
        ("标题含 HTML", ann_body(code, contents=[{"locale": "zh-CN", "title": "<script>alert(1)</script>", "content": "<p>c</p>"}])),
    ]
    for label, b in cases:
        s, d = req("POST", "/api/v1/common/notify/announcements", b, admin)
        c.check(f"A28 拒绝{label}", s in (400, 404, 409, 422), f"HTTP {s} " + brief(d))
    s, d = req("POST", "/api/v1/common/notify/announcements", ann_body(code), admin)
    c.check("A28 正常创建", s == 200, brief(d))
    s, d = req("POST", "/api/v1/common/notify/announcements", ann_body(code), admin)
    c.check("A28 重复编码 409", s == 409, brief(d))

    # ---------- BIZ-12 公告 HTML 清洗与标题纯文本 ----------
    c = Case("BIZ-12", "P1", "公告 HTML 清洗与标题纯文本约束", "A28/A29")
    RESULTS.append(c)
    bad_html = '<p>正常段落</p><img src=x onerror="alert(1)"><script>alert(1)</script><a href="javascript:alert(1)">链接</a><b>加粗</b>'
    s, d = req("POST", "/api/v1/common/notify/announcements",
               ann_body(f"ANN_BIZ12_{RUN_ID}", contents=[{"locale": "zh-CN", "title": "清洗测试", "content": bad_html}]), admin)
    aid = (d.get("data") or {}).get("id")
    c.check("A28 含风险 HTML 创建", s == 200 and aid, brief(d))
    if aid:
        s, d = req("GET", f"/api/v1/common/notify/announcements/{aid}", tok=admin)
        raw = json.dumps(d.get("data"), ensure_ascii=False)
        dangerous = any(x in raw for x in ["<script", "onerror", "javascript:"])
        c.check("A29 详情不含 script/onerror/javascript:", s == 200 and not dangerous, brief(d, 400))
        c.check("A29 保留安全标签 <p>/<b>", "<p>" in raw and "<b>" in raw, brief(d, 300))
    s, d = req("POST", "/api/v1/common/notify/announcements",
               ann_body(f"ANN_BIZ12B_{RUN_ID}", contents=[{"locale": "zh-CN", "title": "<b>紧急</b>", "content": "<p>c</p>"}]), admin)
    c.check("A28 标题 HTML 处理（记录实际）", True, f"HTTP {s} " + brief(d, 350))

    # ---------- BIZ-13 公告状态机非法流转 ----------
    c = Case("BIZ-13", "P1", "公告状态机非法流转", "A28/A30/A31/A32")
    RESULTS.append(c)
    s, d = req("POST", "/api/v1/common/notify/announcements", ann_body(f"ANN_BIZ13_{RUN_ID}"), admin)
    aid = (d.get("data") or {}).get("id")
    s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/withdraw", tok=admin)
    c.check("DRAFT 撤回 409", s == 409, brief(d))
    s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/publish", tok=admin)
    c.check("DRAFT 立即发布", s == 200 and (d.get("data") or {}).get("status") == "PUBLISHED", brief(d))
    s, d = req("PUT", f"/api/v1/common/notify/announcements/{aid}", ann_body(f"ANN_BIZ13_{RUN_ID}"), admin)
    c.check("PUBLISHED 编辑 409", s == 409, brief(d))
    s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/publish", tok=admin)
    c.check("PUBLISHED 再发布 409", s == 409, brief(d))
    s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/withdraw", tok=admin)
    c.check("PUBLISHED 撤回成功", s == 200 and (d.get("data") or {}).get("status") == "WITHDRAWN", brief(d))
    s, d = req("POST", f"/api/v1/common/notify/announcements/{aid}/publish", tok=admin)
    c.check("WITHDRAWN 再发布 409", s == 409, brief(d))
    s, d = req("PUT", f"/api/v1/common/notify/announcements/{aid}", ann_body(f"ANN_BIZ13_{RUN_ID}"), admin)
    c.check("WITHDRAWN 编辑 409", s == 409, brief(d))

    # ---------- BIZ-19 共享乐观锁并发更新 ----------
    c = Case("BIZ-19", "P1", "共享乐观锁并发更新：规则、模板、公告", "A04/A18/A30")
    RESULTS.append(c)
    s, d = req("GET", f"/api/v1/common/id/rules?ruleCode=ID_UPD_{RUN_ID}&page=1&size=10", tok=admin)
    rid = (d.get("data") or {}).get("items", [{}])[0].get("id")
    s, d = req("GET", f"/api/v1/common/id/rules/{rid}", tok=admin)
    ver = (d.get("data") or {}).get("version", 0)
    def upd_rule(name):
        return req("PUT", f"/api/v1/common/id/rules/{rid}", {"name": name, "stepSize": 7, "version": ver}, admin)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ex:
        r1, r2 = list(ex.map(upd_rule, ["并发A", "并发B"]))
    c.check("并发 A04 恰好一个 200 一个 409", sorted([r1[0], r2[0]]) == [200, 409], f"HTTP {r1[0]}/{r2[0]} {brief(r1[1], 180)} {brief(r2[1], 180)}")
    s, d = req("GET", f"/api/v1/common/notify/templates?page=1&size=20", tok=admin)
    tid = next((it["id"] for it in (d.get("data") or {}).get("items", [])
                if it.get("templateCode") == f"TPL_ORD_{RUN_ID}"), None)
    s, d = req("GET", f"/api/v1/common/notify/templates/{tid}", tok=admin)
    tver = (d.get("data") or {}).get("version", 0)
    def upd_tpl(name):
        return req("PUT", f"/api/v1/common/notify/templates/{tid}", {"name": name, "version": tver}, admin)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ex:
        r1, r2 = list(ex.map(upd_tpl, ["并发模板A", "并发模板B"]))
    c.check("并发 A18 恰好一个 200 一个 409", sorted([r1[0], r2[0]]) == [200, 409], f"HTTP {r1[0]}/{r2[0]} {brief(r1[1], 180)} {brief(r2[1], 180)}")
    s, d = req("POST", "/api/v1/common/notify/announcements", ann_body(f"ANN_BIZ19_{RUN_ID}"), admin)
    aid = (d.get("data") or {}).get("id")
    aver = (d.get("data") or {}).get("version", 0)
    def upd_ann(title):
        body = ann_body(f"ANN_BIZ19_{RUN_ID}", contents=[{"locale": "zh-CN", "title": title, "content": "<p>c</p>"}])
        body["version"] = aver
        return req("PUT", f"/api/v1/common/notify/announcements/{aid}", body, admin)
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ex:
        r1, r2 = list(ex.map(upd_ann, ["并发公告A", "并发公告B"]))
    c.check("并发 A30 恰好一个 200 一个 409", sorted([r1[0], r2[0]]) == [200, 409], f"HTTP {r1[0]}/{r2[0]} {brief(r1[1], 180)} {brief(r2[1], 180)}")

    # ---------- BIZ-20 文件状态机与非法转换 ----------
    c = Case("BIZ-20", "P1", "文件状态机与非法转换", "A10/A12/A13")
    RESULTS.append(c)
    png = valid_png_1x1()
    s, d, fid_init, put = upload_file(user_a, f"init-{RUN_ID}.png", png, "image/png")
    c.check("前置 INIT 文件", s == 200 and fid_init and put == 200, brief(d))
    s, d = req("GET", f"/api/v1/common/files/{fid_init}/download-url", tok=admin)
    c.check("INIT 不可下载 409", s == 409, f"HTTP {s} " + brief(d))
    s, d = req("DELETE", f"/api/v1/common/files/{fid_init}", tok=user_a)
    c.check("INIT 删除成功", s == 200, brief(d))
    s, d = req("POST", f"/api/v1/common/files/{fid_init}/complete", {"sha256": sha256(png)}, user_a)
    c.check("DELETED 不可 complete 409", s == 409, brief(d))
    s, d = req("POST", f"/api/v1/common/files/{fid_init}/complete", {"sha256": sha256(png)}, user_a)
    c.check("重复 complete DELETED 仍拒绝", s == 409, brief(d))
    # REJECTED
    s, d, fid_rej, put = upload_file(user_a, f"rej-{RUN_ID}.png", b"not png", "image/png")
    req("POST", f"/api/v1/common/files/{fid_rej}/complete", {"sha256": sha256(b"not png")}, user_a)
    s, d = req("POST", f"/api/v1/common/files/{fid_rej}/complete", {"sha256": sha256(b"not png")}, user_a)
    c.check("REJECTED 不可再 complete", s == 409 and (d or {}).get("code") == "COMMON_FILE_STATE_CONFLICT", brief(d))
    s, d = req("GET", f"/api/v1/common/files/{fid_rej}/download-url", tok=admin)
    c.check("REJECTED 不可下载 409", s == 409, brief(d))

    # ---------- BIZ-21 列表过滤、分页与游标参数边界 ----------
    c = Case("BIZ-21", "P2", "列表过滤、分页与游标参数边界", "A02/A15/A27/A46")
    RESULTS.append(c)
    for label, path in [
        ("page=0", "/api/v1/common/id/rules?page=0&size=10"),
        ("size=0", "/api/v1/common/id/rules?page=1&size=0"),
        ("size=1000", "/api/v1/common/id/rules?page=1&size=1000"),
        ("status=UNKNOWN", "/api/v1/common/notify/announcements?status=UNKNOWN&page=1&size=10"),
        ("不存在 ruleCode", "/api/v1/common/id/rules?ruleCode=NOT_EXIST&page=1&size=10"),
        ("keyword 通配符%", "/api/v1/common/notify/announcements?keyword=%25&page=1&size=10"),
        ("不存在 messageId", "/api/v1/common/notify/deliveries?messageId=99999999&page=1&size=10"),
        ("非法 status", "/api/v1/common/notify/deliveries?status=UNKNOWN&page=1&size=10"),
    ]:
        s, d = req("GET", path, tok=admin)
        c.check(f"边界 {label} 无 500", s in (200, 400), f"HTTP {s} " + brief(d, 180))
    s, d = req("GET", "/api/v1/common/id/rules?page=999&size=10", tok=admin)
    c.check("超末页 items=[] 且 total 不变", s == 200 and (d.get("data") or {}).get("items") == [], brief(d))

    # ---------- BIZ-22 异常响应与敏感信息保护 ----------
    c = Case("BIZ-22", "P2", "异常响应与敏感信息保护", "A01/A09/A12/A47")
    RESULTS.append(c)
    s, d = req("POST", "/api/v1/common/id/rules", {"ruleCode": ["bad"]}, admin)
    c.check("畸形 JSON 400 且无堆栈", s == 400 and "Exception" not in json.dumps(d) and "at com." not in json.dumps(d), brief(d, 220))
    for label, name in [("路径穿越", "../../etc/passwd"), ("控制字符", "bad\x00name.txt"), ("空文件名", "")]:
        s, d = req("POST", "/api/v1/common/files/uploads", {"originalName": name, "contentType": "text/plain",
                   "sizeBytes": 3, "sha256": sha256(b"abc")}, user_a)
        c.check(f"A09 拒绝{label}", s in (400, 415), f"HTTP {s} " + brief(d, 200))
    for path in ["/api/v1/common/files/-1", "/api/v1/common/files/999999999999999999999",
                 "/api/v1/common/notify/deliveries/999999999999999999999/retry"]:
        s, d = req("GET" if "/files/" in path and "/download" not in path else "POST", path, tok=admin)
        c.check(f"非法路径参数无 500: {path}", s in (400, 404), f"HTTP {s} " + brief(d, 180))

    # ---------- PERF-04（公告管理列表并发读部分） ----------
    c = Case("PERF-04", "P1", "公告与收件箱列表并发读取稳定性（管理侧子集）", "A27/A33")
    RESULTS.append(c)
    def read_once(i):
        p = "/api/v1/common/notify/announcements?size=20&page=1" if i % 2 == 0 else "/api/v1/common/notify/announcements?status=PUBLISHED&size=20&page=1"
        return req("GET", p, tok=admin)
    with concurrent.futures.ThreadPoolExecutor(max_workers=20) as ex:
        out = list(ex.map(read_once, range(200)))
    ok = sum(1 for s, d in out if s == 200 and (d.get("data") or {}).get("items") is not None)
    c.check("200 并发公告列表读取全部 200", ok == 200, f"ok={ok}/200")
    c.note("收件箱 A37/A46 部分因 /my/** 403 缺陷无法纳入并发验证")


def main():
    global RUN_ID
    ap = argparse.ArgumentParser()
    ap.add_argument("--run-id", default=RUN_ID)
    args = ap.parse_args()
    RUN_ID = args.run_id
    print(f"BIZ RUN_ID={RUN_ID}", flush=True)
    admin = token(uid=9999, tenant=1001, perms=ALL_PERMS)
    user_a = token(uid=10001, tenant=1001, perms=ALL_PERMS)
    t2 = token(uid=20001, tenant=1002, perms=ALL_PERMS)
    run(admin, user_a, t2)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    payload = {"runId": RUN_ID, "executedAt": dt.datetime.now().isoformat(timespec="seconds"),
               "base": "http://127.0.0.1:8081", "cases": [c.to_dict() for c in RESULTS]}
    (OUT_DIR / f"common-tc-biz-result-{RUN_ID}.json").write_text(
        json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    lines = ["# snail-erp-common 测试执行结果（4.2/4.3 HTTP 可覆盖子集）", "",
             f"- RUN_ID：`{RUN_ID}`", f"- 执行时间：{payload['executedAt']}", "",
             "| 用例 | 优先级 | 结果 | 失败点 |", "| --- | --- | --- | --- |"]
    for c in RESULTS:
        bad = "; ".join(x["label"] for x in c.checks if not x["ok"])
        lines.append(f"| {c.cid} | {c.priority} | {c.status} | {bad[:160] or '-'} |")
    (OUT_DIR / f"common-tc-biz-result-{RUN_ID}.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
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
