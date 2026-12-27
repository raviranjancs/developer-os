# Shilp — Security Architecture

## Phase 1 baseline (done 2026-12-27)

The imported raviranjan-os codebase published working credentials. All of
the following were removed and must be treated as compromised anywhere the
original site still runs:

- Default super-admin username/password (README, `DatabaseSeeder`,
  `AuthServiceImpl` auto-create/auto-repair, `V2` seed migration).
- Default JWT secret (also used to encrypt stored integration credentials)
  and a fallback encryption secret.
- Hard-coded personal recovery email/mobile (entity defaults, seeder,
  auth service, public JS trigger keywords).
- Stealth admin entry points: secret command-palette/AI keywords,
  Ctrl+Shift+A, triple-click/triple-tap logo.
- Known-password local database fallback in `DataSourceConfig`.

### Owner rotation checklist (do this on the live deployment)

1. Set a fresh `JWT_SECRET` (`openssl rand -base64 48`). This invalidates
   all existing tokens **and** makes previously stored integration
   credentials undecryptable — re-connect GitHub/GFG/etc. afterwards.
2. Change the admin password to a new one (12+ chars) that has never been
   committed anywhere.
3. Rotate any database password that matched the old local default.
4. Set `CORS_ALLOWED_ORIGINS` to the real frontend origin(s).
5. Confirm `SPRING_PROFILES_ACTIVE` is `prod` (or unset — prod is default).

## Secrets policy

- No secret has a default value in code, config, seeds, or examples.
  `config.env.example` contains placeholders only.
- `SecretPolicy` validates `app.jwt.secret` (`JWT_SECRET`): at least 32
  characters and not the previously published value (compared by SHA-256
  hash; the value itself is not in the repo). Outside `dev`/`test`/`local`
  profiles, startup **fails** otherwise. In dev/test an ephemeral random
  secret is generated per run.
- First super-admin bootstraps from `SHILP_ADMIN_USERNAME/EMAIL/PASSWORD`
  (min 12 chars) only when no admin exists. Remove the password from the
  environment after first login. The seeder never modifies existing admins.
- Secrets never appear in logs. OTP codes are never written to audit logs
  (they were, before Phase 1).

## Authorization

- `SecurityConfig` is default-deny: `anyRequest().authenticated()`.
  Public matchers cover only the public portfolio reads, contact submit,
  analytics track, AI chat, auth login/refresh/OTP, webhook, health, and
  static assets. `/api/admin/**` always requires `SUPER_ADMIN` or `ADMIN`;
  there is no kill-switch.
- CORS: explicit origin list from `CORS_ALLOWED_ORIGINS`, defaulting to
  localhost dev origins. A configured `*` is ignored (falls back to
  localhost) rather than reflected.
- CSRF is disabled because auth is Bearer-token based, not cookies. If
  cookie auth is introduced (Phase 2 decision), CSRF protection and
  `SameSite` cookies come with it.
- Passwords: BCrypt (cost 12). Login rate limiting + lockout and OTP rate
  limiting exist in `AuthServiceImpl` (in-memory; move to Redis when
  running more than one instance).

## Known gaps (scheduled, not hidden)

- Credential recovery still uses a DB-stored OTP with no delivery channel;
  Phase 2 replaces it with emailed, hashed, single-use reset tokens.
- Refresh tokens are stateless JWTs (not revocable, no rotation tracking);
  Phase 2 adds hashed refresh-token records with rotation + reuse detection.
- No per-user ownership yet — the app is single-owner until Phase 2. Do not
  open registration before ownership scoping and isolation tests land.
- `ddl-auto=update` and disabled Flyway: schema changes are not yet
  migration-controlled in production. Phase 2 enables Flyway after backup.
- Public AI/contact endpoints need verified rate limiting at the edge;
  contact has app-level limits, AI relies on provider quotas.
- GitHub webhook signature is mandatory (fixed pre-import); keep the
  webhook secret configured or the endpoint rejects requests.

## Multi-user rules (Phase 2+, non-negotiable)

- Ownership from authenticated identity only; never trust browser `user_id`.
- Every user-content query owner-scoped; IDOR/cross-tenant tests mandatory.
- No role escalation: roles are server-assigned; signup always yields `USER`.
- Public DTOs exclude private email/phone/ids/billing by construction.
- Payment entitlements only from verified webhooks, idempotently.
- Uploads: type/size validation, ownership checks, object storage (never
  large binaries in PostgreSQL), no executable content.
- Audit logs for sensitive actions (publish, billing, admin operations),
  without secrets or OTPs.

## Phase 2 auth design (2026-12-27)

Decision: **two principal tables, one session system.** `admin_users`
remains the platform-operator account (env bootstrap `SHILP_ADMIN_*`,
unchanged); new `users` holds platform users. Both log in through
`POST /api/v1/auth/login` (registration blocks username/email collisions
with the admin record, so identity is unambiguous) and both receive the
same session shape: 15-minute JWT access token (`principal_type` =
`USER`|`ADMIN`, `token_use=access`, roles claim) + opaque refresh token.

- Refresh tokens are random, stored only as SHA-256 hashes in
  `refresh_tokens`, rotated on every use, family-scoped: presenting an
  already-rotated/revoked token revokes the whole family. Logout revokes
  the family; password change/reset revokes all of the account's tokens.
  Legacy stateless JWT refresh tokens are rejected (log in once more).
- The JWT filter loads the principal from the table named by
  `principal_type`. **The pre-Phase-2 fallback to the primary admin was
  removed** — it would have turned any valid user token into a
  super-admin. A user principal also has admin authorities stripped even
  if a role row is mis-assigned.
- The `/api/__tunnel` internal forwarder now enforces authorization for
  admin and `/api/v1/me/**` targets (it previously forwarded past the
  authorization filter).
- Registration always assigns `ROLE_USER`; client-supplied role fields are
  ignored. Usernames: 3–30 chars `[a-z0-9_]`, reserved names blocked.
  Login/forgot-password errors are generic (no enumeration); auth
  endpoints are rate-limited per IP (in-memory; Redis before multi-instance).
- Email verification / password reset tokens: opaque, hashed, expiring
  (24h / 1h), single-use. Delivery is behind `AuthMailService`; the Phase 2
  implementation is **dev log-only and sends no email**
  (`SHILP_AUTH_MAIL_LOG_TOKENS=true` logs raw tokens for local testing —
  never in production). Wire Resend in Phase 3 before opening signup.
- `/api/v1/me/**` requires `ROLE_USER`; owner id comes only from the JWT;
  cross-user access returns 404. User projects are forced `DRAFT` until
  Phase 4 publishing, and public/admin legacy queries scope to
  `owner_id IS NULL`, so user content cannot leak onto the public site.
