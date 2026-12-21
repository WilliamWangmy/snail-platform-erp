#!/usr/bin/env bash
set -euo pipefail
# 用法: generate-gateway-config.sh [output-dir]
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="${1:-$ROOT_DIR/snail-platform-deploy/nginx/generated}"
mkdir -p "$OUT_DIR"
echo "[skeleton] nginx template: $ROOT_DIR/snail-platform-deploy/nginx/nginx.conf.tmpl"
echo "[skeleton] generated gateway config placeholder at $OUT_DIR"
