# 邮件客户端最小闭环设计

## 目标

让已连接的 IMAP/SMTP 邮箱账号能够手动同步收件箱、浏览最近邮件、阅读纯文本正文，并通过该账号发送纯文本邮件。

## 范围

- 每个账号手动同步收件箱最近 100 封邮件。
- 邮件摘要和纯文本正文缓存到 PostgreSQL。
- 提供收件箱、已发送列表和邮件阅读接口。
- 通过账号的 TLS SMTP 服务发送纯文本邮件，并将发送成功的邮件缓存为已发送邮件。
- 前端提供可操作的收件箱、已发送、刷新、邮件阅读和写邮件界面。

不包含附件、HTML 邮件渲染、搜索、草稿、自动后台同步、删除或标记已读。

## 架构

新增邮件缓存表，邮件记录属于一个邮箱账号并以 IMAP UID 标识来源邮件。同步服务读取 IMAP `INBOX` 最近 100 封邮件，提取发件人、收件人、主题、时间、纯文本正文和已读状态，使用账号与 UID 去重写入缓存。

读取接口只访问缓存，不在页面操作时直接连接 IMAP。发送服务复用解密后的账号凭据和现有 Jakarta Mail 配置，经 SMTPS 发出纯文本邮件；SMTP 成功后将邮件作为 `SENT` 缓存记录写入数据库。这样同步失败或服务商变慢不会阻塞浏览已经缓存的邮件。

## 数据模型

新增 `mail_messages`：

- `id UUID`：本地邮件标识。
- `account_id UUID`：所属邮箱账号。
- `folder VARCHAR(32)`：仅允许 `INBOX` 或 `SENT`。
- `provider_uid BIGINT`：IMAP 邮件 UID；本地发送邮件为 `NULL`。
- `from_address`、`to_addresses`、`subject`、`body_text`：邮件内容。
- `sent_at TIMESTAMPTZ`、`received_at TIMESTAMPTZ`：时间字段。
- `is_read BOOLEAN`：来自 IMAP 的已读状态；本地发送邮件固定为 `true`。
- `created_at`、`updated_at`：审计字段。

对 `(account_id, folder, provider_uid)` 建唯一约束，PostgreSQL 对 `NULL` 保持多个本地发送邮件可用。

## 协议与服务边界

`MailProtocolClient` 新增两个能力：读取收件箱最近邮件，以及发送纯文本邮件。`JakartaMailProtocolClient` 负责 Jakarta Mail 的连接、IMAP UID 与正文提取、以及 SMTP 发送；`ImapSmtpProviderAdapter` 将认证或连接异常统一映射为已有的中文服务商错误。

`MailboxSyncService` 负责账号归属校验、凭据解密、调用适配器、缓存 upsert。`MailMessageService` 负责按当前用户过滤列表和正文。`MailSendService` 负责发送并缓存已发送记录。仓储只处理 SQL 和行映射。

## API

- `POST /api/v1/accounts/{accountId}/messages/sync`：同步该账号收件箱，返回同步数量。
- `GET /api/v1/messages?folder=INBOX|SENT&accountId=<uuid>`：按当前用户列出缓存邮件摘要，按时间倒序。
- `GET /api/v1/messages/{messageId}`：按当前用户获取一封缓存邮件正文。
- `POST /api/v1/messages/send`：请求体含 `accountId`、`to`、`subject`、`bodyText`，返回已发送邮件摘要。

所有写接口继续使用现有 CSRF Token。未归属资源返回 404；不支持的文件夹或缺失参数返回中文 `400`；服务商认证和连接问题返回既有中文错误。

## 前端交互

左侧保留账号与文件夹；收件箱、已发送按钮会请求对应缓存列表。刷新按钮同步当前账号后重新加载列表。点击邮件显示正文。写邮件打开编辑状态，提交后显示结果并切换至已发送列表。没有账号、没有缓存邮件、同步中、发送中和错误均有中文状态反馈。

## 测试与验收

- 使用协议客户端替身测试同步最近 100 封、缓存去重和账号归属。
- 使用 MockMvc 测试同步、列表、正文、发送接口与 CSRF。
- 使用适配器单测验证 SMTP 发送和服务商异常映射。
- 使用前端构建和 lint 验证界面编译。

验收路径：连接账号后点击刷新，收件箱显示已同步邮件；打开任意邮件可看到纯文本正文；填写收件人、主题和正文后发送，已发送列表出现对应邮件。
