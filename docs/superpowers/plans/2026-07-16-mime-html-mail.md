# MIME 地址解码与 HTML 邮件 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 解码邮件地址与主题，并完整存储和隔离展示 HTML 报表邮件。

**Architecture:** 将 MIME 解析从 IMAP 网络客户端提取为纯解析器，输出纯文本与清理后的 HTML。数据库详情链路增加 `bodyHtml`，前端使用无脚本权限的 iframe 展示并动态调整高度。

**Tech Stack:** Java 21、Jakarta Mail、Jsoup、PostgreSQL/Flyway、React 19、TypeScript、Vitest

## Global Constraints

- 远程 HTTP/HTTPS 图片自动加载。
- iframe 不启用脚本、表单、弹窗或顶层导航权限。
- 列表接口不返回 HTML，详情接口返回 HTML。
- 单封格式异常邮件不得中断整批同步。

---

### Task 1: MIME 解码与正文解析

**Files:**
- Create: `backend/src/main/java/com/supermail/provider/imap/MailContent.java`
- Create: `backend/src/main/java/com/supermail/provider/imap/MailHeaderDecoder.java`
- Create: `backend/src/main/java/com/supermail/provider/imap/MimeMessageParser.java`
- Create: `backend/src/test/java/com/supermail/provider/imap/MimeMessageParserTest.java`
- Modify: `backend/pom.xml`
- Modify: `backend/src/main/java/com/supermail/provider/imap/JakartaMailProtocolClient.java`

- [ ] 写 GBK/UTF-8 地址、主题、HTML-only、alternative、mixed 和危险 HTML 的失败测试。
- [ ] 运行 `mvn -q -Dtest=MimeMessageParserTest test`，确认因解析器不存在而失败。
- [ ] 实现地址容错解码、递归 MIME 提取、附件跳过与 Jsoup HTML 清理。
- [ ] 在 `JakartaMailProtocolClient` 中使用新解析器。
- [ ] 重跑测试并确认通过。

### Task 2: HTML 正文持久化

**Files:**
- Create: `backend/src/main/resources/db/migration/V5__add_html_mail_body.sql`
- Modify: `backend/src/main/java/com/supermail/provider/imap/InboundMessage.java`
- Modify: `backend/src/main/java/com/supermail/message/MailMessage.java`
- Modify: `backend/src/main/java/com/supermail/message/MailMessageRepository.java`
- Modify: `backend/src/main/java/com/supermail/message/MailboxSyncService.java`
- Modify: `backend/src/test/java/com/supermail/message/MailMessageRepositoryIT.java`

- [ ] 扩展 Repository 集成测试，要求 HTML 在插入和相同 UID 更新后可读取。
- [ ] 运行目标测试确认编译或断言失败。
- [ ] 增加 `body_html` 迁移并贯通领域模型、同步与 JDBC 映射。
- [ ] 重跑 Repository 测试确认通过。

### Task 3: 详情 API 与历史缓存兼容

**Files:**
- Modify: `backend/src/main/java/com/supermail/message/dto/MailMessageSummary.java`
- Modify: `backend/src/main/java/com/supermail/message/dto/MailMessageDetail.java`
- Modify: `backend/src/test/java/com/supermail/message/MailMessageControllerIT.java`

- [ ] 扩展 Controller 集成测试，断言旧 encoded-word 地址被解码且详情返回 `bodyHtml`。
- [ ] 运行测试确认失败。
- [ ] DTO 输出时调用容错解码器，并只在详情中增加 `bodyHtml`。
- [ ] 重跑 Controller 测试确认通过。

### Task 4: HTML 报表阅读器

**Files:**
- Create: `frontend/src/components/HtmlMessageBody.tsx`
- Modify: `frontend/src/components/MessageReader.tsx`
- Modify: `frontend/src/types.ts`
- Modify: `frontend/src/styles/messages.css`

- [ ] 扩展前端详情类型并创建受限 iframe 组件。
- [ ] 使用 `sandbox="allow-same-origin"`，不启用脚本、表单、弹窗或导航权限。
- [ ] 使用 ResizeObserver 根据正文和远程图片调整 iframe 高度。
- [ ] 有 HTML 时显示 iframe，无 HTML 时保留纯文本阅读器。

### Task 5: 全量验收

- [ ] 运行 `mvn -q test`。
- [ ] 运行 `npm test -- --run && npm run lint && npm run build`。
- [ ] 使用含表格、内联颜色和远程图片的详情数据进行桌面与手机浏览器验收。
- [ ] 确认危险标签不存在、浏览器控制台无错误、页面无横向溢出。
