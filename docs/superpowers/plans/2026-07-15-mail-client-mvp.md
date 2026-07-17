# 邮件客户端最小闭环 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 支持同步收件箱最近 100 封纯文本邮件、阅读缓存邮件以及通过已连接账号发送纯文本邮件。

**Architecture:** IMAP 同步和 SMTP 发送扩展现有 `JakartaMailProtocolClient`，服务层解密已保存凭据并写入 PostgreSQL 缓存。前端仅通过 API 读取缓存、同步和发送，避免页面操作直接依赖邮箱服务商。

**Tech Stack:** Java 21、Spring Boot 3、JdbcTemplate、Flyway、Jakarta Mail、PostgreSQL、React 19、TypeScript、Vite。

## Global Constraints

- 仅支持收件箱、已发送和纯文本正文；不实现附件、HTML、草稿、搜索或自动同步。
- 收件箱同步最近 100 封，以 IMAP UID 去重。
- 所有用户可见文本为中文；绝不记录密码、Token 或邮件正文。
- 所有写 API 维持现有 Cookie + CSRF 约束。

---

### Task 1: 邮件缓存数据层

**Files:**
- Create: `backend/src/main/resources/db/migration/V4__create_mail_messages.sql`
- Create: `backend/src/main/java/com/supermail/message/MailMessage.java`
- Create: `backend/src/main/java/com/supermail/message/MailFolderType.java`
- Create: `backend/src/main/java/com/supermail/message/MailMessageRepository.java`
- Create: `backend/src/test/java/com/supermail/message/MailMessageRepositoryIT.java`

**Interfaces:**
- Produces: `MailMessage`, `MailFolderType`, `MailMessageRepository.upsertInbox`, `listByUser`, `findByIdForUser`, `insertSent`。

- [ ] **Step 1: 写失败的仓储集成测试**

```java
@Test
void upsertsInboxByAccountAndProviderUidAndScopesReadsToOwner() {
    MailMessage original = MailMessage.inbox(accountId, 9L, "a@example.com", "b@example.com", "主题", "正文", Instant.now(), false);
    messages.upsertInbox(original);
    messages.upsertInbox(original.withSubject("新主题"));
    assertThat(messages.listByUser(ownerId, MailFolderType.INBOX, accountId)).singleElement()
            .extracting(MailMessage::subject).isEqualTo("新主题");
    assertThat(messages.findByIdForUser(strangerId, original.id())).isEmpty();
}
```

- [ ] **Step 2: 运行失败测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.message.MailMessageRepositoryIT test`

Expected: 编译失败，提示 `MailMessage` 或 `MailMessageRepository` 未定义。

- [ ] **Step 3: 实现迁移、领域记录和仓储**

```sql
CREATE TABLE mail_messages (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES mail_accounts(id) ON DELETE CASCADE,
    folder VARCHAR(32) NOT NULL,
    provider_uid BIGINT,
    from_address VARCHAR(320) NOT NULL,
    to_addresses TEXT NOT NULL,
    subject TEXT NOT NULL,
    body_text TEXT NOT NULL,
    sent_at TIMESTAMPTZ,
    received_at TIMESTAMPTZ,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_mail_messages_account_folder_uid UNIQUE (account_id, folder, provider_uid)
);
```

`upsertInbox` 使用 `INSERT ... ON CONFLICT (account_id, folder, provider_uid) DO UPDATE` 更新摘要、正文、时间和已读状态；所有读取 SQL 均通过 `mail_accounts.user_id` 限制当前用户。

- [ ] **Step 4: 运行通过测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.message.MailMessageRepositoryIT test`

Expected: 退出码 0。

### Task 2: IMAP 收件箱读取与 SMTP 发送协议

**Files:**
- Create: `backend/src/main/java/com/supermail/provider/imap/InboundMessage.java`
- Create: `backend/src/main/java/com/supermail/provider/imap/OutboundMessage.java`
- Modify: `backend/src/main/java/com/supermail/provider/imap/MailProtocolClient.java`
- Modify: `backend/src/main/java/com/supermail/provider/imap/JakartaMailProtocolClient.java`
- Modify: `backend/src/main/java/com/supermail/provider/imap/ImapSmtpProviderAdapter.java`
- Modify: `backend/src/test/java/com/supermail/provider/imap/ImapSmtpProviderAdapterTest.java`

**Interfaces:**
- Consumes: `ImapSmtpCredentials`。
- Produces: `readInbox(settings, credentials, 100)` 和 `send(settings, credentials, message)`。

- [ ] **Step 1: 写适配器失败测试**

```java
@Test
void delegatesInboxReadAndPlainTextSend() {
    MailProtocolClient client = mock(MailProtocolClient.class);
    ImapSmtpProviderAdapter adapter = new ImapSmtpProviderAdapter(client);
    when(client.readInbox(settings, credentials, 100)).thenReturn(List.of(inbound));
    assertThat(adapter.readInbox(settings, credentials, 100)).containsExactly(inbound);
    adapter.send(settings, credentials, outbound);
    verify(client).send(settings, credentials, outbound);
}
```

- [ ] **Step 2: 运行失败测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.provider.imap.ImapSmtpProviderAdapterTest test`

Expected: 编译失败，提示读取或发送方法不存在。

- [ ] **Step 3: 实现协议扩展**

`JakartaMailProtocolClient.readInbox` 打开 IMAP `INBOX`，从末尾向前读取最多 100 封 `Message`，用 `UIDFolder.getUID(message)` 生成稳定 UID；用 `getFrom`、`getAllRecipients`、`getSubject`、`getSentDate`、`isSet(Flags.Flag.SEEN)` 提取元数据。正文只接受 `text/plain`，对 multipart 递归查找首个 `text/plain` part，其他内容返回空正文。

`send` 构造 `MimeMessage`，设置发件人为账号邮箱、收件人 `TO`、主题、`setText(bodyText, UTF_8)`，再通过已连接的 `smtps` `Transport.sendMessage` 发送。适配器将 `MessagingException` 映射为已有中文服务商错误。

- [ ] **Step 4: 运行通过测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.provider.imap.ImapSmtpProviderAdapterTest test`

Expected: 退出码 0。

### Task 3: 同步、读取与发送 API

**Files:**
- Create: `backend/src/main/java/com/supermail/message/MailboxSyncService.java`
- Create: `backend/src/main/java/com/supermail/message/MailMessageService.java`
- Create: `backend/src/main/java/com/supermail/message/MailMessageController.java`
- Create: `backend/src/main/java/com/supermail/message/dto/SendMailRequest.java`
- Create: `backend/src/main/java/com/supermail/message/dto/MailMessageSummary.java`
- Create: `backend/src/main/java/com/supermail/message/dto/MailMessageDetail.java`
- Modify: `backend/src/main/java/com/supermail/account/MailAccountController.java`
- Modify: `backend/src/main/java/com/supermail/common/api/ApiExceptionHandler.java`
- Create: `backend/src/test/java/com/supermail/message/MailMessageControllerIT.java`

**Interfaces:**
- Consumes: Task 1 仓储和 Task 2 适配器。
- Produces: `POST /api/v1/accounts/{accountId}/messages/sync`、`GET /api/v1/messages`、`GET /api/v1/messages/{id}`、`POST /api/v1/messages/send`。

- [ ] **Step 1: 写失败的 MockMvc 集成测试**

```java
mockMvc.perform(post("/api/v1/accounts/{id}/messages/sync", accountId)
        .cookie(session, csrfCookie).header("X-XSRF-TOKEN", csrf))
    .andExpect(status().isOk()).andExpect(jsonPath("$.messageCount").value(1));
mockMvc.perform(get("/api/v1/messages").param("folder", "INBOX").param("accountId", accountId.toString()).cookie(session))
    .andExpect(status().isOk()).andExpect(jsonPath("$[0].subject").value("主题"));
mockMvc.perform(post("/api/v1/messages/send").cookie(session, csrfCookie).header("X-XSRF-TOKEN", csrf)
        .contentType(MediaType.APPLICATION_JSON).content("{...}"))
    .andExpect(status().isCreated());
```

- [ ] **Step 2: 运行失败测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.message.MailMessageControllerIT test`

Expected: 404，因为 API 尚未注册。

- [ ] **Step 3: 实现服务与控制器**

同步服务通过 `accounts.findById(userId, accountId)` 进行归属校验，读取 100 封后转换成 `MailMessage.inbox` 并 upsert，返回 `{"status":"COMPLETED","messageCount":n}`。消息服务的列表和详情均使用当前用户范围仓储读取。发送服务验证收件人、通过账号归属校验和解密凭据调用适配器，成功后 `insertSent`，返回 `201`。

- [ ] **Step 4: 运行通过测试与后端全量测试**

Run: `cd backend && mvn -q -Dtest=com.supermail.message.MailMessageControllerIT test && mvn -q test`

Expected: 退出码 0。

### Task 4: 可操作邮件工作台

**Files:**
- Modify: `frontend/src/main.tsx`
- Modify: `frontend/src/styles/index.css`

**Interfaces:**
- Consumes: Task 3 JSON API 和现有 `request`、`requestText`。
- Produces: 可点击的收件箱、已发送、刷新、邮件详情、写信和发送交互。

- [ ] **Step 1: 先写前端交互验收清单**

```text
1. 已连接账号时，点击刷新显示同步中，完成后展示收件箱列表。
2. 点击邮件列表项，右侧显示主题、发件人、时间和纯文本正文。
3. 点击写邮件，右侧显示收件人、主题、正文和发送按钮。
4. 发送成功后切换到已发送，并显示刚发送的主题。
5. 没有账号、没有邮件、同步/发送失败均显示中文反馈。
```

- [ ] **Step 2: 实现状态和 API 调用**

在 `App` 中维护 `activeFolder`、`selectedMessage`、`composeOpen`、`busy`。加载账号后选择第一个账号；`sync` 调用新的消息同步接口；`loadMessages` 请求 `/api/v1/messages`；点击摘要请求详情；发送表单使用 `requestText('/api/v1/auth/csrf')` 和 `/api/v1/messages/send`。

- [ ] **Step 3: 实现界面状态**

将静态导航按钮绑定到 `activeFolder`，将静态空白阅读窗格替换为邮件详情或写信表单。使用现有图标和 4px 圆角视觉语言；固定列表、正文和编辑区尺寸，移动端仍可访问列表与编辑操作。

- [ ] **Step 4: 构建与静态检查**

Run: `cd frontend && npm run build && npm run lint`

Expected: 构建成功、lint 无 error。

### Task 5: 端到端验收与文档

**Files:**
- Modify: `README.md`

- [ ] **Step 1: 更新 README**

补充邮件同步、查看和发送 API，注明首期限制为最近 100 封纯文本收件箱邮件。

- [ ] **Step 2: 本地验收**

Run: `cd backend && mvn -q test && cd ../frontend && npm run build && npm run lint`

Expected: 命令全部以退出码 0 完成；浏览器中刷新、阅读和写信路径均可操作。
