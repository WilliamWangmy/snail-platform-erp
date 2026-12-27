#!/usr/bin/env bash
# 启动本地开发 JWKS 签发服务（RS256，端口 18081）。
# 用途：本地/演示环境下 snail-platform-app 的 OIDC 发行方（issuer-uri/jwk-set-uri 指向本服务）。
# 停止：Ctrl+C 或结束进程；生产环境请替换为真实身份提供方。
set -e
DIR="$(cd "$(dirname "$0")" && pwd)"
JAVAC="${JAVA_HOME:-}/bin/javac"
[ -x "$JAVAC" ] || JAVAC="$(command -v javac || echo "/c/Program Files/Java/jdk-21.0.13.0.3/bin/javac.exe")"
JAVA="$(command -v java || echo "/c/Program Files/Java/jdk-21.0.13.0.3/bin/java.exe")"

if [ ! -f "$DIR/JwtJwksServerAll.class" ] || [ "$DIR/JwtJwksServerAll.java" -nt "$DIR/JwtJwksServerAll.class" ]; then
  "$JAVAC" -d "$DIR" "$DIR/JwtJwksServerAll.java"
fi
exec "$JAVA" -cp "$DIR" JwtJwksServerAll
