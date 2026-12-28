# 轻量网关（Nginx）

默认模板 `nginx.conf.tmpl` 提供 HTTPS 终止、TLS 1.2/1.3、安全响应头、请求体限制和 `/api/` 限流。生成脚本：

```bash
BFF_ADMIN_UPSTREAM=127.0.0.1:8080 \
GATEWAY_PORT=8443 \
GATEWAY_HOST=erp.example.com \
TLS_CERT=/etc/nginx/tls/server.crt \
TLS_KEY=/etc/nginx/tls/server.key \
bash scripts/generate-gateway-config.sh deploy/nginx/generated
```

- 必填环境变量缺失、格式非法或模板存在未渲染占位符时脚本非零退出，且不会覆盖已有 `nginx.conf`。
- `TLS_CERT` / `TLS_KEY` 必须是运行 Nginx 的容器内绝对路径，生成器不负责签发或挂载证书。
- 该脚本只生成配置资产，不负责启动/重载 Nginx；上线前请在目标环境执行 `nginx -t`。
