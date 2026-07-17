# 后端日志体系设计

## 目标

基于 Spring Boot 已有的 SLF4J + Logback 完善后端日志体系，使 API 请求、关键业务操作和异常可通过请求 ID 串联排查，同时保证敏感信息不进入日志文件。

## 日志输出

- 新增 `logback-spring.xml` 统一管理输出格式和滚动策略。
- 本地开发输出易读控制台日志，并写入日志文件。
- 普通日志写入 `backend/logs/super-mail.log`。
- `ERROR` 日志额外写入 `backend/logs/super-mail-error.log`。
- 文件按天和单文件 `100MB` 双重滚动，保留 `30` 天，总量上限 `3GB`。
- 日志目录可通过 `LOG_PATH` 环境变量覆盖，默认值为 `logs`。
- `com.supermail` 日志级别继续由 `APP_LOG_LEVEL` 控制，默认 `DEBUG`；框架根日志默认 `INFO`。

## 请求链路

- 扩展现有 `ApiRequestLoggingFilter`，优先接收合法的 `X-Request-ID`，否则生成 UUID。
- 请求处理期间将请求 ID 写入 SLF4J MDC 的 `requestId` 字段。
- 响应始终返回 `X-Request-ID`，便于前后端和日志关联。
- `finally` 中清理 MDC，防止 Servlet 线程复用导致链路 ID 泄漏。
- 请求完成日志记录 method、path、status、durationMs、requestId 和 remoteAddr。
- 不记录 query 参数、请求头、请求体或响应体。

## 业务日志

以下关键流程增加结构化参数日志：

- 注册和登录：记录结果、用户 ID、耗时及稳定错误码，不记录密码和认证令牌。
- 邮箱账号连接：记录用户 ID、账号 ID、脱敏邮箱、provider 和状态，不记录授权码或加密密文。
- 邮件同步：记录账号 ID、开始时间、完成数量、耗时和异常类型，不记录邮件正文。
- 邮件发送：记录账号 ID、脱敏收件地址、主题长度、正文长度、结果和耗时，不记录完整主题与正文。
- AI 配置及调用：记录用户 ID、模型名、脱敏服务主机、操作类型、耗时和结果，不记录 API Key、完整提示词或模型完整输出。

日志级别约定：

- `INFO`：关键业务开始、成功及状态变化。
- `DEBUG`：资源 ID、数量、耗时和诊断上下文。
- `WARN`：预期内失败、外部服务失败及可恢复异常。
- `ERROR`：非预期异常，并保留异常堆栈。

## 敏感信息保护

- 新增集中式日志脱敏工具，至少支持邮箱地址和 URL 主机提取。
- 禁止记录密码、邮箱授权码、API Key、JWT、Cookie、CSRF Token、加密密文、邮件正文、完整 AI 提示词和模型响应。
- 异常日志不得直接打印可能含第三方响应正文的对象；只记录已知安全字段和异常类型。

## 测试

- 验证请求 ID 写入响应头和 MDC，并在请求结束后清理。
- 验证客户端合法请求 ID可复用，非法或过长值会重新生成。
- 验证邮箱脱敏和 URL 主机提取不会泄露凭据。
- 验证 Logback 配置可随 Spring Boot 测试上下文加载。
- 运行后端定向测试及一次全量测试。

## 非本期范围

- ELK、Loki、OpenTelemetry 或远程日志采集平台。
- JSON 结构化日志编码器。
- 数据库 SQL 参数全文打印。
- 前端日志采集。
