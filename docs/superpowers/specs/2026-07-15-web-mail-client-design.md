# Web Mail Client Design

## 1. Purpose and delivery scope

Build a web-based email client for an individual or small team. A user can add
multiple third-party mail accounts, browse a unified inbox or a single account,
read mail, send mail, and perform everyday message actions.

The first deliverable is intentionally a vertical slice rather than a complete
replacement for Gmail or Outlook. It supports Gmail, Microsoft 365/Outlook.com,
and standards-compliant IMAP/SMTP providers. It must work with provider OAuth
where available and retain user credentials only in encrypted form.

### In scope for the first release

- App login and per-user data isolation.
- Account connection and removal for Gmail, Microsoft, and generic IMAP/SMTP.
- OAuth connection flow for Gmail and Microsoft; username/password or app
  password for generic IMAP/SMTP.
- Unified inbox and account-specific folder views.
- Incremental background synchronization, manual refresh, and sync status.
- Message list, message reader, attachments, conversation grouping where the
  provider exposes sufficient headers.
- Compose, reply, reply-all, and forward with attachments.
- Mark read/unread, star, archive, delete, move, and provider folder refresh.
- Full-text search across stored message metadata and bodies.
- A safe HTML rendering policy: sanitized body and blocked remote images by
  default.

### Explicitly out of scope for the first release

- Calendar, contacts, tasks, enterprise directory, and shared mailboxes.
- Server-side filters/rules, labels/categories editing, templates, signatures,
  send-later, undo-send, and AI features.
- End-to-end encrypted mailbox support.
- Multi-region deployment, high-availability clustering, and a dedicated search
  cluster.

These items remain compatible extension points but do not delay the first
usable release.

## 2. Product experience

The application is a dense, quiet work surface rather than a marketing page.
Desktop uses three panes: account and folder navigation on the left, message
list in the middle, and a reading pane on the right. On narrow screens, the
three panes become separate navigable views. Compose opens in a modal or a
dedicated route and preserves drafts locally while the user works.

Primary navigation:

- Unified Inbox: combines Inbox messages from all connected accounts.
- Account Inbox: filters to a selected account and its provider folders.
- Starred, Sent, Drafts, Trash: shown when the corresponding provider folder
  exists; otherwise omitted.
- Global search: spans the current user’s synced content, with account and
  folder filters.
- Account settings: add, reconnect, diagnose, remove, and inspect the latest
  sync result.

The UI always labels the originating account in unified views and exposes a
visible sync state. A send operation is not reported as successful until the
provider accepts it; failures retain the compose content and display a clear,
actionable reason.

## 3. Chosen architecture

Use a modular Spring Boot monolith. It keeps the first release operationally
simple while retaining hard boundaries between account providers, synchronization,
message operations, sending, and search. Provider-specific code lives behind a
shared Java interface, so adding JMAP or a private enterprise adapter later does
not alter application-level mail behavior.

```mermaid
flowchart LR
  UI[React web client] --> API[Spring Boot API]
  API --> ACC[Account module]
  API --> MSG[Mail module]
  API --> SEND[Send module]
  API --> SEARCH[Search module]
  API --> DB[(PostgreSQL)]
  API --> REDIS[(Redis)]
  API --> OBJ[Object storage]
  WORKER[Sync worker] --> DB
  WORKER --> ADAPTERS[Provider adapters]
  ADAPTERS --> GMAIL[Gmail API]
  ADAPTERS --> MS[Microsoft Graph]
  ADAPTERS --> IMAP[IMAP / SMTP]
```

### Runtime modules

| Module | Responsibility |
| --- | --- |
| `auth` | Application identity, sessions, user ownership checks. |
| `account` | Connected account lifecycle, OAuth callbacks, encrypted credentials, account health. |
| `provider` | Uniform adapter contract and Gmail, Microsoft, IMAP/SMTP implementations. |
| `sync` | Initial and incremental folder/message sync, retries, rate-limit handling, task scheduling. |
| `mail` | Message, thread, folder, state-change, and attachment read APIs. |
| `compose` | Draft, recipients, content, attachment preparation, reply/forward context. |
| `send` | Outbound submission, idempotency, provider result recording, retry policy where safe. |
| `search` | Query parsing and PostgreSQL full-text search over the local mail index. |
| `storage` | Object-storage attachment access, signed download URLs, retention hooks. |

### Provider choice

| Provider class | Initial transport | Reason |
| --- | --- | --- |
| Gmail | Gmail API | Reliable delta semantics and OAuth support; can later add push notifications. |
| Microsoft 365 / Outlook.com | Microsoft Graph | Modern OAuth permissions and mail operations without legacy password auth. |
| Other providers | IMAP + SMTP | Broad compatibility for personal and corporate mail hosts. |
| Future | JMAP adapter | Cleaner synchronization model where a provider supports it. |

The application must never rely on browser-to-provider calls for mail data. The
backend owns provider access so tokens, credentials, rate limits, and retries
stay out of the browser.

## 4. Technical stack

### Backend

- Java 21, Spring Boot 3.5+, and Maven 3.8+.
- Spring MVC for the initial API; virtual threads may be evaluated later, but
  mail protocol access remains isolated from request threads through workers.
- Spring Security with OAuth2 Client for provider authorization and a separate
  app-session authentication mechanism.
- PostgreSQL 16+ for transactional data and first-stage full-text search.
- Redis 7+ for short-lived synchronization locks, rate-limit coordination,
  cached counters, and background queue support.
- MyBatis-Plus for persistence and explicit SQL where list/search performance
  needs control.
- Jakarta Mail via Angus Mail for IMAP/SMTP.
- Official Gmail API Java client and Microsoft Graph Java SDK.
- S3-compatible object storage: MinIO locally; S3, OSS, COS, or equivalent in
  production.
- Flyway database migrations, JUnit 5, Testcontainers, and WireMock for tests.

### Frontend

- React with TypeScript and Vite.
- React Router, TanStack Query, and a lightweight local store such as Zustand.
- Tailwind CSS plus a small project-owned component layer; Lucide icons.
- DOMPurify or an equivalent sanitizer before rendering HTML mail bodies.

### Deployment baseline

- Containerized frontend and backend, PostgreSQL, Redis, and MinIO for local
  development through Docker Compose.
- Runtime configuration supplied through environment variables and a secrets
  manager in production.
- A single worker process profile may run beside the API initially; it is
  deployable as a separate process when sync load warrants it.

## 5. Provider adapter contract

Each adapter implements a provider-neutral contract. Application modules do not
call Gmail, Graph, or IMAP classes directly.

```java
public interface MailProviderAdapter {
    ProviderType type();
    AccountAuthorization beginAuthorization(AuthorizationRequest request);
    ConnectedAccount completeAuthorization(AuthorizationCallback callback);
    SyncPage listFolderChanges(SyncCursor cursor);
    StoredMessage fetchMessage(ProviderMessageRef messageRef);
    SendResult send(OutboundMessage message, IdempotencyKey key);
    void applyMessageAction(ProviderMessageRef messageRef, MessageAction action);
    AttachmentStream openAttachment(ProviderAttachmentRef attachmentRef);
}
```

Adapters normalize provider differences into a common internal model. They may
advertise capabilities such as `ARCHIVE`, `STAR`, `MOVE`, or `THREADS`; the UI
only enables an action when it is supported by the selected account. Failed
requests are converted to typed errors: authorization expired, invalid
configuration, rate limited, transient provider failure, and permanent provider
rejection.

## 6. Data model

All mutable mailbox data belongs to a `user_id`; every repository query must
scope on it. Provider identifiers are stored alongside internal UUIDs and are
unique per account, never globally assumed.

| Entity | Key fields | Notes |
| --- | --- | --- |
| `users` | `id`, `email`, `password_hash` or external identity fields | App user identity. |
| `mail_accounts` | `id`, `user_id`, `provider_type`, `email`, `display_name`, `status`, `encrypted_secret` | One connected mailbox. |
| `mail_folders` | `id`, `account_id`, `provider_id`, `name`, `role`, `sync_cursor` | Provider folders and sync cursors. |
| `mail_threads` | `id`, `user_id`, `subject_normalized`, `latest_at`, `message_count` | Best-effort local conversation grouping. |
| `mail_messages` | `id`, `account_id`, `folder_id`, `provider_id`, `thread_id`, sender/recipient fields, subject, body fields, timestamps, flags | Message metadata and normalized body. |
| `message_folder_links` | `message_id`, `folder_id` | A message can belong to multiple provider folders/labels. |
| `attachments` | `id`, `message_id`, `provider_id`, file metadata, object key | Content fetched lazily or cached subject to policy. |
| `drafts` | `id`, `user_id`, `account_id`, recipient/content fields, `version` | Supports local draft persistence and optimistic locking. |
| `outbound_messages` | `id`, `draft_id`, `idempotency_key`, `status`, provider message ref, error | Durable submission history. |
| `sync_jobs` | `id`, `account_id`, `folder_id`, `kind`, `status`, attempts, timestamps | Audit trail and retry coordination. |

Credentials and OAuth refresh tokens use envelope encryption: an application
data-encryption key protects each record-level secret, while the master key is
supplied by a managed KMS or protected runtime secret. No secret is returned by
an API, logged, or included in telemetry.

## 7. Key flows

### Connect an account

1. User selects Gmail, Microsoft, or custom IMAP/SMTP.
2. For OAuth providers, backend creates a state-bound authorization request;
   frontend redirects to the provider; callback is validated server-side.
3. For custom IMAP/SMTP, backend validates encrypted settings with a harmless
   capability/login check and asks for an app password where needed.
4. Backend stores the account and encrypted credential, discovers folders, and
   queues an initial sync.
5. UI shows the account as `SYNCING`, then `ACTIVE` when an inbox pass
   completes. An error state retains diagnostic-safe details and reconnect path.

### Synchronize mail

1. Initial sync fetches recent message headers, then bodies on demand or by a
   bounded backfill policy; it never attempts to mirror unbounded historical
   mail synchronously in a request.
2. Incremental sync uses Gmail history IDs, Microsoft delta links, or IMAP UID
   and UIDVALIDITY tracking depending on the adapter.
3. Workers write local changes transactionally, update the sync cursor only
   after success, then emit an internal event for UI counter invalidation.
4. Transient failures retry with exponential backoff and jitter. Credential or
   permission failures mark the account `REAUTH_REQUIRED`; repeated
   configuration failures mark it `ERROR` without endless retries.

### Send a message

1. Frontend saves compose state as a versioned draft and uploads attachments to
   object storage through a short-lived authorized upload flow.
2. Submit creates an `outbound_messages` row with a client idempotency key.
3. Worker or request path invokes the selected adapter. A repeated key returns
   the original terminal result rather than sending duplicate mail.
4. On acceptance, the message is marked `SENT` and appears in local Sent data
   after provider sync. On failure, the draft remains editable and the error is
   shown without losing recipients or body.

## 8. API shape

Use REST JSON under `/api/v1`; user identity comes from the app session, never
from a client-supplied user ID.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/accounts` | List visible account health and capabilities. |
| `POST` | `/accounts/oauth/{provider}/authorize` | Begin Gmail or Microsoft authorization. |
| `GET` | `/accounts/oauth/{provider}/callback` | Complete provider callback. |
| `POST` | `/accounts/imap` | Validate and add custom IMAP/SMTP account. |
| `DELETE` | `/accounts/{accountId}` | Disconnect account and revoke/remove local secrets. |
| `POST` | `/accounts/{accountId}/sync` | Queue a manual sync and return job status. |
| `GET` | `/folders` | List folders available to the current user. |
| `GET` | `/messages` | Paginated message list with account/folder/search filters. |
| `GET` | `/messages/{messageId}` | Read one local message and safe body representation. |
| `POST` | `/messages/{messageId}/actions` | Execute a supported action with optimistic state. |
| `GET` | `/messages/{messageId}/attachments/{attachmentId}` | Stream or redirect to authorized attachment content. |
| `GET/PUT` | `/drafts/{draftId}` | Load and version-update a draft. |
| `POST` | `/outbound-messages` | Submit a draft with an idempotency key. |

The list endpoint uses cursor pagination ordered by provider-received timestamp
and internal ID. Search requires at least two non-whitespace characters and
returns only the same fields used in the normal message list.

## 9. Security and privacy requirements

- Enforce server-side ownership checks for every account, folder, message,
  draft, attachment, and job.
- Request the least Gmail and Microsoft OAuth permission set needed for the
  released features; document each scope and why it is needed.
- Encrypt provider tokens, SMTP passwords, and IMAP passwords at rest; redact
  them from exceptions, support dumps, logs, traces, and metrics.
- Require TLS for OAuth callbacks, API traffic, IMAP/SMTP connections, and
  object storage in production.
- Sanitize HTML mail and block remote content by default. Do not execute mail
  scripts, forms, iframes, or inline event handlers.
- Render attachment downloads only after authorization. Treat executable and
  suspicious types as downloads, not browser-inline content.
- Limit account connection, sync, search, attachment, and outbound-send rates
  per user and account.
- Store audit records for account connection/removal, reauthorization, and
  outbound submission; never store raw secret values in audits.

Provider OAuth consent verification, privacy policy, and production callback
domains are delivery requirements before launching to external users.

## 10. Reliability and operations

- Sync and send activities have correlation IDs across API, job, and provider
  logs.
- Job status is durable and visible for account diagnostics.
- Health endpoints cover database, Redis, object storage, and worker heartbeat.
- Metrics include sync latency, sync errors by provider, queue depth, send
  success/failure, provider rate-limit events, and search latency.
- Initial retention policy: retain synchronized messages and cached attachments
  until account removal. Account removal deletes provider credentials promptly
  and queues local-data deletion; a later policy can offer selective retention.

## 11. Test strategy and acceptance criteria

Testing layers:

- Unit tests for adapter normalization, MIME parsing, encryption boundaries,
  message action capability logic, and idempotency.
- Spring MVC integration tests for authentication, ownership checks, validation,
  pagination, search, and error responses using Testcontainers PostgreSQL and
  Redis.
- Adapter contract tests using WireMock for Gmail and Microsoft; GreenMail or a
  controlled IMAP/SMTP server for generic mail behavior.
- Browser end-to-end tests for connect, initial sync state, reading, composing,
  retryable send failure, and account isolation.

The first release is accepted when a user can connect a Gmail account, a
Microsoft account, and a generic IMAP/SMTP account; see each inbox in a unified
view; read and search synchronized mail; send/reply/forward with an attachment;
perform supported message actions; and recover from an expired authorization
without exposing another user’s data or provider credentials.

## 12. Delivery decomposition

This design should be implemented as incremental, independently testable
milestones:

1. Foundation: repository, local runtime, app authentication, schema, shared
   error and encryption primitives.
2. Provider foundation: adapter contract plus generic IMAP/SMTP connection,
   folder discovery, and send flow.
3. Mail core: local message model, sync jobs, folders, message APIs, and basic
   web mailbox UI.
4. OAuth providers: Gmail and Microsoft connection, incremental synchronization,
   and provider actions.
5. Compose, attachments, search, operational diagnostics, and end-to-end hardening.

This ordering produces a usable mail client early, while isolating provider
complexity behind a tested contract.
