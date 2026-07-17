# Mail Client Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Create a runnable Java and React foundation for the web mail client with application users, secure sessions, database migrations, encrypted secret primitives, and local services.

**Architecture:** The repository contains a Spring Boot backend and React frontend. Spring Boot owns the data boundary, authentication, validation, encrypted secret handling, and future provider adapters; React owns the browser session and mailbox frame. PostgreSQL and Redis run locally through Docker Compose.

**Tech Stack:** Java 21, Spring Boot 3.5+, Maven 3.8+, Spring MVC, Spring Security, MyBatis-Plus, Flyway, PostgreSQL 16, Redis 7, React 19, TypeScript, Vite, React Router, TanStack Query, Zustand, Tailwind CSS, JUnit 5, Testcontainers, Docker Compose.

## Global Constraints

- Use Java 21 and Spring Boot 3.5+.
- Use PostgreSQL 16+ for transactional data and Redis 7+ for sessions, locks, caches, and future queue support.
- All mutable data queries must scope to the authenticated user; user IDs never come from client input.
- Provider tokens, SMTP passwords, and IMAP passwords must be encrypted at rest and never returned or logged.
- REST JSON uses the `/api/v1` prefix.
- Require TLS in production for API and provider traffic; local Docker Compose may use loopback HTTP.
- This directory is not a Git repository. Do not initialize or commit without explicit user authorization.

---

## Target File Structure

```text
.
  .env.example
  .gitignore
  docker-compose.yml
  README.md
  backend/
    pom.xml
    src/main/java/com/supermail/
      SuperMailApplication.java
      config/SecurityConfig.java
      common/api/ApiError.java
      common/api/ApiExceptionHandler.java
      common/crypto/EnvelopeEncryptor.java
      common/crypto/AesGcmEnvelopeEncryptor.java
      common/crypto/EncryptedValue.java
      auth/AuthController.java
      auth/AuthService.java
      auth/AuthRepository.java
      auth/User.java
      auth/dto/{RegisterRequest,LoginRequest,SessionResponse}.java
      health/HealthController.java
    src/main/resources/
      application.yml
      db/migration/V1__create_users.sql
    src/test/java/com/supermail/
      SuperMailApplicationTest.java
      auth/{AuthRepositoryIT,AuthControllerIT}.java
      common/crypto/AesGcmEnvelopeEncryptorTest.java
      health/HealthControllerIT.java
      security/OwnershipBoundaryIT.java
  frontend/
    package.json
    vite.config.ts
    src/main.tsx
    src/app/{App,router}.tsx
    src/features/auth/{api,session-store,LoginPage}.tsx
    src/features/mail/MailShell.tsx
    src/lib/http.ts
    src/styles/index.css
```

## Task 1: Bootstrap backend, frontend, and local dependencies

**Files:**
- Create: `.gitignore`, `.env.example`, `docker-compose.yml`, `README.md`
- Create: `backend/pom.xml`, `backend/src/main/java/com/supermail/SuperMailApplication.java`
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/test/java/com/supermail/SuperMailApplicationTest.java`
- Create: `frontend/package.json`, `frontend/vite.config.ts`, `frontend/src/main.tsx`, `frontend/src/styles/index.css`

**Interfaces:**
- Produces: `mvn spring-boot:run` on port 8080; `npm run dev` on port 5173; PostgreSQL service `postgres:5432` and Redis service `redis:6379`.

- [ ] **Step 1: Write the failing context test**

```java
package com.supermail;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class SuperMailApplicationTest {
    @Test
    void contextLoads() {}
}
```

- [ ] **Step 2: Verify it fails**

Run: `cd backend && mvn -q -Dtest=com.supermail.SuperMailApplicationTest test`

Expected: FAIL because the Maven project and application class do not exist.

- [ ] **Step 3: Implement the smallest runnable project**

Create `SuperMailApplication.java`:

```java
package com.supermail;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SuperMailApplication {
    public static void main(String[] args) {
        SpringApplication.run(SuperMailApplication.class, args);
    }
}
```

`pom.xml` must declare Spring Boot, dependency management, Java toolchain 21, and dependencies for web, validation, security, Flyway, PostgreSQL, MyBatis-Plus, Redis, JUnit 5, and Testcontainers. `application.yml` must read `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, and `APP_ENCRYPTION_KEY`; enable Flyway.

Create Compose services for PostgreSQL 16 and Redis 7 with named volumes and health checks. Add non-secret local values to `.env.example`, including a Base64 32-byte example encryption key. Add `.env`, `node_modules/`, `backend/target/`, and `frontend/dist/` to `.gitignore`.

Initialize Vite React TypeScript with `dev`, `build`, and `lint` scripts; the initial app must render a plain `Super Mail` heading.

- [ ] **Step 4: Verify the runnable baseline**

Run: `cd backend && mvn -q -Dtest=com.supermail.SuperMailApplicationTest test`

Expected: PASS.

Run: `cd frontend && npm install && npm run build`

Expected: PASS.

Run: `docker compose --env-file .env.example up -d postgres redis && docker compose ps`

Expected: PostgreSQL and Redis are healthy.

## Task 2: Add the user table and repository boundary

**Files:**
- Create: `backend/src/main/resources/db/migration/V1__create_users.sql`
- Create: `backend/src/main/java/com/supermail/auth/User.java`
- Create: `backend/src/main/java/com/supermail/auth/AuthRepository.java`
- Create: `backend/src/test/java/com/supermail/auth/AuthRepositoryIT.java`

**Interfaces:**
- Produces: `Optional<User> findByEmail(String email)` and `User insert(User user)`.
- Later account records reference `users(id)` using `ON DELETE CASCADE`.

- [ ] **Step 1: Write the failing repository test**

```java
@Test
void insertsAndFindsAUserByNormalizedEmail() {
    User created = repository.insert(User.newUser("Alice@Example.com", "hash"));

    assertThat(repository.findByEmail("alice@example.com"))
        .hasValueSatisfying(user -> assertThat(user.id()).isEqualTo(created.id()));
}
```

- [ ] **Step 2: Verify it fails**

Run: `cd backend && mvn -q -Dtest=com.supermail.auth.AuthRepositoryIT test`

Expected: FAIL because the migration and repository are absent.

- [ ] **Step 3: Implement schema and data access**

Create this migration:

```sql
CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_users_email UNIQUE (email)
);
```

Create immutable `User(UUID id, String email, String passwordHash, Instant createdAt, Instant updatedAt)`. `User.newUser` trims and lowercases email using `Locale.ROOT` and generates a UUID. Implement only insert and lookup in `AuthRepository` with MyBatis-Plus or mapper SQL. The integration test uses Testcontainers PostgreSQL and Flyway.

- [ ] **Step 4: Verify persistence**

Run: `cd backend && mvn -q -Dtest=com.supermail.auth.AuthRepositoryIT test`

Expected: PASS.

## Task 3: Add registration, login, session, and error APIs

**Files:**
- Create: `backend/src/main/java/com/supermail/auth/dto/RegisterRequest.java`
- Create: `backend/src/main/java/com/supermail/auth/dto/LoginRequest.java`
- Create: `backend/src/main/java/com/supermail/auth/dto/SessionResponse.java`
- Create: `backend/src/main/java/com/supermail/auth/AuthService.java`
- Create: `backend/src/main/java/com/supermail/auth/AuthController.java`
- Create: `backend/src/main/java/com/supermail/config/SecurityConfig.java`
- Create: `backend/src/main/java/com/supermail/common/api/ApiError.java`
- Create: `backend/src/main/java/com/supermail/common/api/ApiExceptionHandler.java`
- Create: `backend/src/test/java/com/supermail/auth/AuthControllerIT.java`

**Interfaces:**
- Consumes: `AuthRepository.insert(User)`, `AuthRepository.findByEmail(String)`.
- Produces: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/session`.
- A successful login or registration sets HTTP-only `SUPERMAIL_SESSION` and returns `SessionResponse(UUID userId, String email, String csrfToken)`.

- [ ] **Step 1: Write failing HTTP tests**

```java
@Test
void registerCreatesSessionAndAllowsSessionLookup() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
            .contentType(APPLICATION_JSON)
            .content("{\"email\":\"alice@example.com\",\"password\":\"correct-horse-battery\"}"))
        .andExpect(status().isCreated())
        .andExpect(cookie().httpOnly("SUPERMAIL_SESSION", true))
        .andReturn();

    mockMvc.perform(get("/api/v1/auth/session")
            .cookie(result.getResponse().getCookie("SUPERMAIL_SESSION")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("alice@example.com"));
}

@Test
void loginDoesNotRevealWhetherEmailExists() throws Exception {
    mockMvc.perform(post("/api/v1/auth/login")
            .contentType(APPLICATION_JSON)
            .content("{\"email\":\"nobody@example.com\",\"password\":\"wrong-password\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
}
```

- [ ] **Step 2: Verify the route tests fail**

Run: `cd backend && mvn -q -Dtest=com.supermail.auth.AuthControllerIT test`

Expected: FAIL with missing endpoints.

- [ ] **Step 3: Implement authentication**

Validate emails with `@Email`; require passwords from 12 to 128 characters. Hash passwords with `BCryptPasswordEncoder`. Registration reports `EMAIL_ALREADY_REGISTERED`; unknown email and wrong password both report `INVALID_CREDENTIALS`.

Store opaque session IDs in Redis with a 24-hour TTL. Use a `SUPERMAIL_SESSION` cookie with `HttpOnly`, `SameSite=Lax`, path `/`, and `Secure` controlled by `app.security.cookie-secure`. Generate and store a per-session CSRF token. Require `X-CSRF-TOKEN` on all authenticated state-changing requests. Permit only auth endpoints and health anonymously; protect all other `/api/v1/**` endpoints.

Return errors in this shape:

```json
{"code":"INVALID_CREDENTIALS","message":"Email or password is incorrect.","requestId":"uuid"}
```

Do not log authentication request bodies or passwords.

- [ ] **Step 4: Verify authentication behavior**

Run: `cd backend && mvn -q -Dtest=com.supermail.auth.AuthControllerIT test`

Expected: PASS.

## Task 4: Implement encrypted-secret primitives

**Files:**
- Create: `backend/src/main/java/com/supermail/common/crypto/EncryptedValue.java`
- Create: `backend/src/main/java/com/supermail/common/crypto/EnvelopeEncryptor.java`
- Create: `backend/src/main/java/com/supermail/common/crypto/AesGcmEnvelopeEncryptor.java`
- Create: `backend/src/main/java/com/supermail/common/crypto/SecretDecryptionException.java`
- Create: `backend/src/test/java/com/supermail/common/crypto/AesGcmEnvelopeEncryptorTest.java`

**Interfaces:**
- Consumes: Base64 `APP_ENCRYPTION_KEY`.
- Produces: `EncryptedValue encrypt(byte[] plaintext, String context)` and `byte[] decrypt(EncryptedValue encrypted, String context)`.

- [ ] **Step 1: Write failing cryptography tests**

```java
@Test
void decryptsForSameContextAndRejectsDifferentContext() {
    EncryptedValue value = encryptor.encrypt("refresh-token".getBytes(UTF_8), "account:123");

    assertThat(encryptor.decrypt(value, "account:123")).isEqualTo("refresh-token".getBytes(UTF_8));
    assertThatThrownBy(() -> encryptor.decrypt(value, "account:456"))
        .isInstanceOf(SecretDecryptionException.class);
}

@Test
void usesAFreshIvForEveryEncryption() {
    EncryptedValue first = encryptor.encrypt("same".getBytes(UTF_8), "account:123");
    EncryptedValue second = encryptor.encrypt("same".getBytes(UTF_8), "account:123");

    assertThat(first.iv()).isNotEqualTo(second.iv());
}
```

- [ ] **Step 2: Verify the tests fail**

Run: `cd backend && mvn -q -Dtest=com.supermail.common.crypto.AesGcmEnvelopeEncryptorTest test`

Expected: FAIL because no encryptor exists.

- [ ] **Step 3: Implement AES-256-GCM**

Define `EncryptedValue(String keyVersion, byte[] iv, byte[] ciphertext)`; its `toString()` must redact byte arrays. Decode and validate an exactly 32-byte Base64 key on startup. Implement `AES/GCM/NoPadding` with a fresh secure 12-byte IV and `context.getBytes(UTF_8)` as authenticated additional data. `SecretDecryptionException` must not include key, IV, ciphertext, or plaintext values. Expose the encryptor as a Spring bean only.

- [ ] **Step 4: Verify crypto**

Run: `cd backend && mvn -q -Dtest=com.supermail.common.crypto.AesGcmEnvelopeEncryptorTest test`

Expected: PASS.

Run: `rg -n "refresh-token|smtp password|APP_ENCRYPTION_KEY=" --glob '!**/.env' .`

Expected: only documentation/example values; no real secret.

## Task 5: Add health route and browser-authenticated shell

**Files:**
- Create: `backend/src/main/java/com/supermail/health/HealthController.java`
- Create: `backend/src/test/java/com/supermail/health/HealthControllerIT.java`
- Create: `frontend/src/lib/http.ts`
- Create: `frontend/src/features/auth/api.ts`
- Create: `frontend/src/features/auth/session-store.ts`
- Create: `frontend/src/features/auth/LoginPage.tsx`
- Create: `frontend/src/features/mail/MailShell.tsx`
- Create: `frontend/src/app/router.tsx`
- Create: `frontend/src/app/App.tsx`
- Modify: `frontend/src/main.tsx`, `frontend/src/styles/index.css`

**Interfaces:**
- Consumes: Task 3 auth endpoints.
- Produces: public `GET /api/v1/health`, UI routes `/login` and `/mail`, and `http<T>(path, init)`.

- [ ] **Step 1: Write failing health test**

```java
@Test
void healthIsPublicAndReturnsUp() throws Exception {
    mockMvc.perform(get("/api/v1/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
}
```

- [ ] **Step 2: Verify it fails**

Run: `cd backend && mvn -q -Dtest=com.supermail.health.HealthControllerIT test`

Expected: FAIL with 404.

- [ ] **Step 3: Implement health and frontend**

Make the health route return `{"status":"UP"}` without dependency/version details. Configure backend CORS only for `http://localhost:5173`, credentials enabled, and `X-CSRF-TOKEN` permitted; never use wildcard origins with credentials.

`http.ts` uses `credentials: "include"`, parses the backend error type, and adds `X-CSRF-TOKEN` from session state on unsafe requests. The session store loads the current session, logs in, registers, and logs out. The router redirects unauthenticated users from `/mail` to `/login`. `MailShell` is a responsive three-area layout (navigation, empty list, empty reader) and does not claim mail sync works.

- [ ] **Step 4: Verify health and UI build**

Run: `cd backend && mvn -q -Dtest=com.supermail.health.HealthControllerIT test`

Expected: PASS.

Run: `cd frontend && npm run build`

Expected: PASS.

## Task 6: Establish the default authorization boundary and runbook

**Files:**
- Create: `backend/src/test/java/com/supermail/security/OwnershipBoundaryIT.java`
- Modify: `README.md`

**Interfaces:**
- Consumes: Tasks 1-5.
- Produces: a verified default-deny API policy and reproducible local runbook.

- [ ] **Step 1: Write the boundary test**

```java
@Test
void protectedApiNamespaceRejectsAnonymousCalls() throws Exception {
    mockMvc.perform(get("/api/v1/accounts"))
        .andExpect(status().isUnauthorized());
}
```

- [ ] **Step 2: Verify the test fails before default-deny policy is complete**

Run: `cd backend && mvn -q -Dtest=com.supermail.security.OwnershipBoundaryIT test`

Expected: FAIL until `SecurityConfig` protects unknown API routes.

- [ ] **Step 3: Complete security policy and operations documentation**

Explicitly permit only registration, login, session, logout, and health. Require authentication for all remaining `/api/v1/**` requests. Include prerequisites, environment variables, Docker startup, backend/frontend commands, migration behavior, test commands, cookie policy, and production secrets-manager requirements in `README.md`. State that provider credentials are not implemented in this milestone and must never be put in `.env.example`.

- [ ] **Step 4: Run final verification**

Run: `cd backend && mvn -q test`

Expected: PASS.

Run: `cd frontend && npm run build`

Expected: PASS.

Run: `docker compose --env-file .env.example config --quiet`

Expected: exit code 0.

## Plan Self-Review

- Foundation scope covers the spec’s Java/Spring Boot, React, PostgreSQL, Redis, Flyway, user isolation boundary, encryption primitive, security, local runtime, and frontend shell requirements.
- Provider adapters, account connection, sync, message operations, send, attachment storage, and search form the next independent milestone and are intentionally excluded from this first executable plan.
- The API prefix, session-cookie name, and encryption context semantics are consistent throughout.
- No task relies on an unspecified endpoint, interface, or secret value.
