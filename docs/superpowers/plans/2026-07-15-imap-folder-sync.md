# IMAP Folder Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Discover and persist the folders of an authenticated IMAP account through an explicit, owner-scoped sync request.

**Architecture:** Extend the IMAP protocol client with a folder-discovery operation that returns provider folder identifiers and names. A sync service decrypts credentials only while invoking the adapter, replaces the account's locally cached folders transactionally, and returns safe folder metadata through REST.

**Tech Stack:** Java 21, Spring Boot 3.5, Maven, Angus Mail, Flyway, PostgreSQL, JUnit 5, Mockito.

## Global Constraints

- Every account and folder query is scoped to the current application user.
- Credentials remain encrypted at rest and never appear in API responses or exceptions.
- The sync request discovers folders only; it does not fetch messages in this milestone.
- Provider network calls are bounded by the existing TLS and timeout policy.

---

### Task 1: Add the folder persistence boundary

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__create_mail_folders.sql`
- Create: `backend/src/main/java/com/supermail/mailfolder/MailFolder.java`
- Create: `backend/src/main/java/com/supermail/mailfolder/MailFolderRepository.java`
- Test: `backend/src/test/java/com/supermail/mailfolder/MailFolderRepositoryIT.java`

**Interfaces:** `replaceForAccount(UUID accountId, List<MailFolder> folders)` and `findAllByUserId(UUID userId)`.

- [ ] Write a Testcontainers repository test that inserts an owner, account, and folders, then proves another user cannot list them.
- [ ] Run `cd backend && mvn -q -Dtest=MailFolderRepositoryIT test`; expect compilation failure.
- [ ] Create a table with `id`, `account_id`, `provider_id`, `name`, `role`, and unique `(account_id, provider_id)`; implement transactional replace and owner-scoped list query.
- [ ] Re-run the repository test; expect PASS.

### Task 2: Discover folders through the IMAP adapter

**Files:**
- Modify: `backend/src/main/java/com/supermail/provider/imap/MailProtocolClient.java`
- Modify: `backend/src/main/java/com/supermail/provider/imap/JakartaMailProtocolClient.java`
- Modify: `backend/src/main/java/com/supermail/provider/imap/ImapSmtpProviderAdapter.java`
- Test: `backend/src/test/java/com/supermail/provider/imap/ImapSmtpProviderAdapterTest.java`

**Interfaces:** `List<DiscoveredFolder> discoverFolders(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)`.

- [ ] Write a fake-client adapter test that returns `INBOX` and `Sent`, asserting normalized provider folder values are returned without credentials.
- [ ] Run `cd backend && mvn -q -Dtest=ImapSmtpProviderAdapterTest test`; expect failure.
- [ ] Implement recursive IMAPS folder listing with `Folder.list("*")`, closing the Store in `finally`, and preserve provider folder full names as identifiers.
- [ ] Re-run the adapter test; expect PASS.

### Task 3: Add owner-scoped sync and folder APIs

**Files:**
- Create: `backend/src/main/java/com/supermail/sync/FolderSyncService.java`
- Create: `backend/src/main/java/com/supermail/mailfolder/MailFolderController.java`
- Modify: `backend/src/main/java/com/supermail/account/MailAccountService.java`
- Test: `backend/src/test/java/com/supermail/mailfolder/MailFolderControllerIT.java`

**Interfaces:** `POST /api/v1/accounts/{accountId}/sync` triggers discovery; `GET /api/v1/folders` lists current-user folders.

- [ ] Write an MVC test using a mocked provider adapter: account owner can trigger sync and list folders; a second user receives no folder data.
- [ ] Run `cd backend && mvn -q -Dtest=MailFolderControllerIT test`; expect failure.
- [ ] Decrypt account credentials only inside `FolderSyncService`, invoke discovery, persist replacement folders, and return `{status:"COMPLETED", folderCount:n}`. The controller derives user ID from the authenticated session.
- [ ] Re-run the MVC test, then `cd backend && mvn -q test`; expect PASS.

### Task 4: Document and verify

**Files:**
- Modify: `README.md`

- [ ] Document the manual sync endpoint and state that this milestone discovers folders but does not yet download messages.
- [ ] Run `cd frontend && npm run build && npm run lint`; expect PASS.

## Plan Self-Review

- This plan establishes the folder data and sync boundary needed before message synchronization.
- Gmail/Microsoft sync, incremental cursors, background scheduling, and message persistence are intentionally separate follow-on slices.
