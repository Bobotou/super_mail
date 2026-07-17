# 超级邮箱

一个 Web 邮件客户端基础项目，包含本地注册登录、加密保存 IMAP/SMTP 邮箱账号，以及 PostgreSQL/Redis 本地开发服务。

## 本地启动

1. 如需本地覆盖配置，可以复制 `.env.example` 为 `.env`。
2. 启动基础服务：`docker compose --env-file .env.example up -d postgres redis`
3. 本地开发启动后端：`cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=local`
4. 启动前端：`cd frontend && npm install && npm run dev`

后端默认监听 `8080`，前端默认监听 `5173`，PostgreSQL 使用 `5432`，Redis 使用 `6379`。

## 可用接口

- `GET /api/v1/health` 返回公开健康状态。
- `POST /api/v1/auth/register`、`POST /api/v1/auth/login`、`GET /api/v1/auth/session`、`POST /api/v1/auth/logout` 管理浏览器会话 Cookie。
- `GET /api/v1/auth/csrf` 签发受保护写请求需要的 CSRF 令牌。
- `GET /api/v1/accounts` 列出当前用户已连接的邮箱账号。
- `POST /api/v1/accounts/imap` 会先校验 TLS IMAP（端口 `993`）和 TLS SMTP（端口 `465`），再用 AES-256-GCM 加密保存账号用户名和应用专用密码。校验成功的账号状态为 `ACTIVE`；邮件同步和 SMTP 发信尚未实现。
- `POST /api/v1/accounts/{accountId}/sync` 发现并保存该账号的 IMAP 文件夹列表。
- `GET /api/v1/folders` 列出当前用户缓存的文件夹。本阶段只同步文件夹，不下载邮件内容。

所有受保护的写请求都需要携带 CSRF 接口签发的 `X-XSRF-TOKEN` 请求头和 `XSRF-TOKEN` Cookie。账号凭据不会通过 API 返回。

## 验证

```bash
cd backend && mvn test
cd ../frontend && npm run build && npm run lint
```

普通启动必须显式提供 `APP_ENCRYPTION_KEY`，其值为 RFC 4648 标准 Base64 编码的随机 32 字节密钥，可用 `openssl rand -base64 32` 生成。输入必须与解码后重新编码的规范文本完全一致，不允许空白、URL-safe 字母表、缺失或多余 padding；32 字节密钥必须保留末尾的 `=`。缺失密钥或在普通 profile 使用仓库已知的本地开发密钥字节时，后端会拒绝启动。固定开发密钥只存在于 `local`/`test` profile；生产部署应使用密钥管理服务注入独立密钥，并设置 `APP_ENCRYPTION_KEY_VERSION`。不要把可用密钥、邮箱服务商密码、OAuth 客户端密钥或刷新令牌放进 `.env.example`。

AI 服务地址默认只允许解析到公共互联网地址，并只允许 HTTP/HTTPS 的 `80`/`443` 端口。需要连接 Ollama、LM Studio 等本地兼容服务时，只能在 `local` profile 显式设置 `APP_AI_ALLOW_LOCAL_DESTINATIONS=true`；该开关在普通 profile 下会导致启动失败，默认值始终为 `false`。
