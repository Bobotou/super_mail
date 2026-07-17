# IMAP/SMTP Validation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Validate a custom IMAP/SMTP connection before persisting it, then expose a safe active/error account state without ever returning or logging credentials.

**Architecture:** Keep mail protocols behind a provider-neutral `MailProviderAdapter` contract. The IMAP/SMTP adapter receives decrypted credentials only inside the service, opens TLS-only protocol connections, performs harmless authentication/capability checks, and maps failures to a safe typed exception. The account module persists only encrypted credentials and the final status.

**Tech Stack:** Java 21, Spring Boot 3.5, Maven, Jakarta Mail (Angus), JUnit 5, Mockito, PostgreSQL, Flyway.

## Global Constraints

- Do not log, serialize, return, or include the IMAP/SMTP username or password in exception messages.
- Only implicit TLS endpoints are accepted in this milestone: IMAPS port 993 and SMTPS port 465.
- Every account lookup and mutation remains scoped to the authenticated user ID.
- Provider calls do not run in the browser or request controller.
- This repository is not a Git repository; do not initialize or commit it.

---

## Target File Structure

```text
backend/
  pom.xml
  src/main/java/com/supermail/
    account/
      AddImapAccountCommand.java
      ImapSmtpCredentials.java
      MailAccountService.java
      MailAccountRepository.java
    provider/
      MailProviderAdapter.java
      ProviderConnectionException.java
      imap/ImapSmtpConnectionSettings.java
      imap/ImapSmtpProviderAdapter.java
  src/test/java/com/supermail/
    account/MailAccountServiceTest.java
    provider/imap/ImapSmtpProviderAdapterTest.java
```

### Task 1: Add the provider contract and TLS settings model

**Files:**
- Modify: `backend/pom.xml`
- Create: `backend/src/main/java/com/supermail/provider/MailProviderAdapter.java`
- Create: `backend/src/main/java/com/supermail/provider/ProviderConnectionException.java`
- Create: `backend/src/main/java/com/supermail/provider/imap/ImapSmtpConnectionSettings.java`
- Test: `backend/src/test/java/com/supermail/provider/imap/ImapSmtpConnectionSettingsTest.java`

**Interfaces:**
- Produces `void validate(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)`.
- `ImapSmtpConnectionSettings` has `imapHost`, `imapPort`, `smtpHost`, `smtpPort`; valid ports are exactly 993 and 465.

- [ ] **Step 1: Write the failing settings test**

```java
@Test
void rejectsNonTlsPorts() {
    assertThatThrownBy(() -> new ImapSmtpConnectionSettings("imap.example.com", 143, "smtp.example.com", 587))
            .isInstanceOf(IllegalArgumentException.class);
}
```

- [ ] **Step 2: Run the test**

Run: `cd backend && mvn -q -Dtest=ImapSmtpConnectionSettingsTest test`

Expected: compilation failure because the settings type does not exist.

- [ ] **Step 3: Implement the settings and adapter contract**

Add Angus Mail dependency `org.eclipse.angus:angus-mail`. Define a minimal provider contract containing `ProviderType type()` and `void validate(...)`. Make settings reject blank hosts and non-993/465 ports with generic validation messages that contain no credential values.

- [ ] **Step 4: Verify the settings test**

Run: `cd backend && mvn -q -Dtest=ImapSmtpConnectionSettingsTest test`

Expected: PASS.

### Task 2: Implement bounded TLS IMAP/SMTP validation

**Files:**
- Create: `backend/src/main/java/com/supermail/provider/imap/ImapSmtpProviderAdapter.java`
- Test: `backend/src/test/java/com/supermail/provider/imap/ImapSmtpProviderAdapterTest.java`

**Interfaces:**
- Consumes `ImapSmtpConnectionSettings` and `ImapSmtpCredentials`.
- Produces `ProviderConnectionException` with a safe public reason: `INVALID_CONFIGURATION` or `AUTHENTICATION_FAILED`.

- [ ] **Step 1: Write the failing adapter test**

```java
@Test
void mapsAuthenticationFailureWithoutLeakingCredentials() {
    var adapter = new ImapSmtpProviderAdapter(sessionFactoryThatThrowsAuthenticationFailure());

    assertThatThrownBy(() -> adapter.validate(settings, credentials))
            .isInstanceOf(ProviderConnectionException.class)
            .hasMessage("Unable to authenticate with the mail provider.")
            .hasMessageNotContaining("alice")
            .hasMessageNotContaining("app-password");
}
```

- [ ] **Step 2: Run the test**

Run: `cd backend && mvn -q -Dtest=ImapSmtpProviderAdapterTest test`

Expected: compilation failure because the adapter does not exist.

- [ ] **Step 3: Implement bounded protocol validation**

Use `imaps` and `smtps` stores/transports with `mail.*.ssl.enable=true`, `mail.*.connectiontimeout=10000`, and `mail.*.timeout=10000`. Connect and authenticate IMAP, query capabilities or folder access, then connect/authenticate SMTP and close both resources in `finally` blocks. Convert authentication exceptions to `AUTHENTICATION_FAILED`; convert all other mail exceptions to `INVALID_CONFIGURATION`; retain the original cause but use a credential-free public message.

- [ ] **Step 4: Verify the adapter test**

Run: `cd backend && mvn -q -Dtest=ImapSmtpProviderAdapterTest test`

Expected: PASS.

### Task 3: Persist validated account state

**Files:**
- Modify: `backend/src/main/java/com/supermail/account/AddImapAccountCommand.java`
- Modify: `backend/src/main/java/com/supermail/account/MailAccount.java`
- Modify: `backend/src/main/java/com/supermail/account/MailAccountRepository.java`
- Modify: `backend/src/main/java/com/supermail/account/MailAccountService.java`
- Modify: `backend/src/main/java/com/supermail/account/dto/AddImapAccountRequest.java`
- Test: `backend/src/test/java/com/supermail/account/MailAccountServiceTest.java`

**Interfaces:**
- Consumes `MailProviderAdapter.validate(settings, credentials)`.
- Produces an `ACTIVE` `MailAccountResponse` only after validation succeeds; no database insert occurs when validation fails.

- [ ] **Step 1: Write the failing service test**

```java
@Test
void persistsAnActiveAccountOnlyAfterProviderValidation() {
    service.addImapAccount(userId, command);

    verify(adapter).validate(command.settings(), new ImapSmtpCredentials("alice", "app-password"));
    verify(repository).insert(accountCaptor.capture());
    assertThat(accountCaptor.getValue().status()).isEqualTo(AccountStatus.ACTIVE);
}
```

- [ ] **Step 2: Run the service test**

Run: `cd backend && mvn -q -Dtest=MailAccountServiceTest test`

Expected: FAIL because the service currently persists `PENDING` without provider validation.

- [ ] **Step 3: Extend the request and service boundary**

Require `imapHost`, `imapPort`, `smtpHost`, and `smtpPort` in the request. Build settings before credential encryption, validate through the IMAP/SMTP adapter, then encrypt and persist the credentials with `ACTIVE` status. Do not persist a failed validation attempt. Continue returning only `id`, `providerType`, `email`, and `status`.

- [ ] **Step 4: Verify account service and controller tests**

Run: `cd backend && mvn -q -Dtest=MailAccountServiceTest,MailAccountControllerIT test`

Expected: PASS.

### Task 4: Document and verify the vertical slice

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Document connection requirements**

State that custom account validation currently accepts TLS IMAP on port 993 and TLS SMTP on port 465, requires an app password where a provider requires it, and does not sync or send mail yet.

- [ ] **Step 2: Run full verification**

Run: `cd backend && mvn -q test`

Expected: PASS.

Run: `cd frontend && npm run build && npm run lint`

Expected: PASS.

## Plan Self-Review

- The scope creates one testable vertical slice: secure custom account validation and activation.
- OAuth, folder discovery, synchronization, message persistence, and outbound delivery are intentionally excluded because they are separate protocol and data-model milestones.
- The plan defines public error semantics and prevents credential exposure in both successful and failed paths.
