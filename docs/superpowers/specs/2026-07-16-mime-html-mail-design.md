# MIME 地址解码与 HTML 邮件设计

## 目标

正确显示 RFC 2047 编码的发件人、收件人和主题，并完整展示以 HTML、表格或 multipart 形式发送的日报邮件。

## 根因

- 邮件同步使用 `Address.toString()` 保存地址，导致 `=?GBK?...?=` encoded-word 原样进入数据库和接口。
- 正文提取只处理 `text/plain`，HTML-only 邮件返回空字符串。
- `mail_messages`、领域模型和详情接口没有 HTML 正文字段，前端无法获得或展示 HTML。

## 地址与主题解码

- 同步时使用 Jakarta Mail 的 Unicode 地址格式化能力解码 InternetAddress 的显示名。
- 主题通过 MIME 文本解码器处理，兼容 GBK、UTF-8 和合法 RFC 2047 encoded-word。
- DTO 输出时再次执行容错解码，使数据库中已经缓存的旧地址和旧主题无需重新同步即可正常显示。
- 单个地址保留“显示名 <邮箱地址>”结构；没有显示名时只显示邮箱地址。
- 解码失败时返回原始值，不让单封异常邮件中断整批同步。

## MIME 正文解析

- 新建结构化正文结果 `MailContent(bodyText, bodyHtml)`，取代仅返回字符串的 `plainText`。
- `text/plain` 写入纯文本候选；`text/html` 写入 HTML 候选。
- `multipart/alternative` 同时保留纯文本与 HTML，HTML 用于富内容阅读，纯文本用于搜索和降级。
- `multipart/mixed` 与 `multipart/related` 递归遍历正文部分，忽略普通附件。
- HTML-only 邮件生成纯文本降级内容，避免列表搜索与无 HTML 客户端得到空正文。
- 暂不实现 CID 内嵌附件替换；远程 HTTP/HTTPS 图片自动加载。

## 存储与接口

- Flyway 新增 `body_html TEXT`，允许为空。
- `InboundMessage`、`MailMessage`、Repository 和 `MailMessageDetail` 增加 `bodyHtml`。
- 同步 upsert 同时更新 `body_text` 与 `body_html`，重新同步可修复已有邮件。
- 列表接口不返回 HTML，避免列表请求体积膨胀；详情接口返回 `bodyHtml`。

## 前端展示与安全

- 有 `bodyHtml` 时使用 sandboxed iframe 的 `srcDoc` 展示；没有时继续使用纯文本阅读器。
- iframe 自动加载 HTML 中的远程 HTTP/HTTPS 图片。
- sandbox 不启用 `allow-scripts`、`allow-forms`、`allow-popups` 或 `allow-top-navigation`。
- HTML 在写入 iframe 前移除脚本、表单、嵌套框架、对象和事件处理属性，同时保留表格与内联样式。
- iframe 高度依据内容自动调整，并设置合理最小高度，邮件正文不出现内部双滚动条。

## 测试与验收

- GBK、UTF-8 编码显示名和主题能够正确解码。
- 多收件人地址保持正确分隔和可读格式。
- HTML-only、multipart/alternative、multipart/mixed 邮件均提取正确。
- HTML 报表表格、内联颜色和远程图片正常显示。
- script、form、iframe、object 和 `on*` 事件属性不能执行。
- 纯文本邮件展示行为不回归。
- 重新同步相同 UID 后可更新历史邮件的地址与 HTML 正文。
