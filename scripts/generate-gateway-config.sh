#!/usr/bin/env bash
set -euo pipefail
# 用法: generate-gateway-config.sh [output-dir]
#
# 通过环境变量渲染 Nginx 配置（避免把证书路径/上游地址硬编码进仓库）：
#   BFF_ADMIN_UPSTREAM  必填，BFF 管理端上游，格式 host:port
#   GATEWAY_PORT        必填，HTTPS 监听端口（1-65535）
#   GATEWAY_HOST        必填，server_name（域名、IP 或 localhost）
#   TLS_CERT            必填，证书文件路径（容器内绝对路径，如 /etc/nginx/tls/server.crt）
#   TLS_KEY             必填，私钥文件路径（容器内绝对路径，如 /etc/nginx/tls/server.key）
# 生成结果写入 <output-dir>/nginx.conf；任一变量缺失/格式非法/模板残留占位符均非零退出，且不覆盖旧文件。

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEMPLATE="$ROOT_DIR/deploy/nginx/nginx.conf.tmpl"
OUT_DIR="${1:-$ROOT_DIR/deploy/nginx/generated}"

fail() {
    echo "[gateway-config] 错误: $*" >&2
    exit 1
}

[[ -f "$TEMPLATE" ]] || fail "模板不存在: $TEMPLATE"

require_var() {
    local name="$1"
    [[ -n "${!name:-}" ]] || fail "缺少必填环境变量 $name"
}

for name in BFF_ADMIN_UPSTREAM GATEWAY_PORT GATEWAY_HOST TLS_CERT TLS_KEY; do
    require_var "$name"
done

[[ "$GATEWAY_PORT" =~ ^[0-9]{1,5}$ ]] && (( GATEWAY_PORT >= 1 && GATEWAY_PORT <= 65535 )) \
    || fail "GATEWAY_PORT 必须是 1-65535 的整数"
[[ "$GATEWAY_HOST" =~ ^[A-Za-z0-9.*_-]+$ ]] \
    || fail "GATEWAY_HOST 仅允许字母、数字、点、星号、下划线和连字符"
[[ "$BFF_ADMIN_UPSTREAM" =~ ^[A-Za-z0-9._-]+:[0-9]{1,5}$ ]] \
    || fail "BFF_ADMIN_UPSTREAM 必须为 host:port 格式（仅允许字母、数字、点、下划线、连字符）"
upstream_port="${BFF_ADMIN_UPSTREAM##*:}"
(( upstream_port >= 1 && upstream_port <= 65535 )) || fail "BFF_ADMIN_UPSTREAM 端口必须在 1-65535 之间"
[[ "$TLS_CERT" =~ ^/[A-Za-z0-9._/-]+$ ]] \
    || fail "TLS_CERT 必须是绝对路径且仅允许字母、数字、点、下划线、连字符和斜杠"
[[ "$TLS_KEY" =~ ^/[A-Za-z0-9._/-]+$ ]] \
    || fail "TLS_KEY 必须是绝对路径且仅允许字母、数字、点、下划线、连字符和斜杠"

mkdir -p "$OUT_DIR"
TMP_FILE="$(mktemp "$OUT_DIR/.nginx.conf.tmp.XXXXXX")"
cleanup() {
    rm -f "${TMP_FILE:-}"
}
trap cleanup EXIT

rendered="$(<"$TEMPLATE")"
rendered="${rendered//\$\{BFF_ADMIN_UPSTREAM\}/$BFF_ADMIN_UPSTREAM}"
rendered="${rendered//\$\{GATEWAY_PORT\}/$GATEWAY_PORT}"
rendered="${rendered//\$\{GATEWAY_HOST\}/$GATEWAY_HOST}"
rendered="${rendered//\$\{TLS_CERT\}/$TLS_CERT}"
rendered="${rendered//\$\{TLS_KEY\}/$TLS_KEY}"

if [[ "$rendered" == *'${'* ]]; then
    fail "模板中仍有未渲染的占位符，请检查模板变量"
fi
printf '%s\n' "$rendered" > "$TMP_FILE"
chmod 0644 "$TMP_FILE"
mv -f "$TMP_FILE" "$OUT_DIR/nginx.conf"
trap - EXIT
echo "[gateway-config] 已生成: $OUT_DIR/nginx.conf"
