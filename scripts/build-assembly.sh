#!/usr/bin/env bash
set -euo pipefail
# 用法: build-assembly.sh <assembly-module-path> [maven-args...]
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULE="${1:?assembly module path is required, e.g. snail-platform-assembly/snail-platform-assembly-presets/snail-trade-app}"
shift || true
cd "$ROOT_DIR"
mvn -pl "$MODULE" -am package "$@"
