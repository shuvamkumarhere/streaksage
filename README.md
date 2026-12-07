# StreakSage: Backend Habit Tracking Platform

StreakSage is a backend service for tracking daily habits. Users create habits, mark them done each day, and get back **streaks** (consecutive days completed) and **statistics** (completion counts, completion rate, best streak).

The service keeps the user-facing API fast. An API call does only the minimum synchronous work: validate the request and write one row. Everything expensive happens **asynchronously through Kafka**: streak calculation, analytics, the audit log, and archival. The results are **pre-computed into MySQL and pushed into Redis**, so read endpoints almost never touch the database.

**Frontend:** a separate React + Redux app lives in [`../streaksage-ui`](../streaksage-ui), built and hosted independently (see section 15).

**Stack:** Java 8 · Spring Boot 2.7 · Spring Security + JWT · MySQL 8 · Redis 7 · Apache Kafka 3.7 (KRaft) · Flyway · Docker Compose · Spring Boot Actuator · Micrometer · Prometheus · Grafana

---

## Table of contents

1. [Quick start](#1-quick-start)
2. [Architecture](#2-architecture)
3. [Project structure](#3-project-structure)
4. [Database schema](#4-database-schema)
5. [Kafka design](#5-kafka-design)
6. [Redis caching strategy](#6-redis-caching-strategy)
7. [Streak algorithm](#7-streak-algorithm)
8. [REST API](#8-rest-api)
9. [Happy flow, step by step](#9-happy-flow-step-by-step)
10. [Observability](#10-observability)
11. [Configuration](#11-configuration)
12. [Testing](#12-testing)
13. [Design decisions & trade-offs](#13-design-decisions--trade-offs)
14. [Troubleshooting](#14-troubleshooting)
15. [Frontend (separate repo folder)](#15-frontend-separate-repo-folder)
16. [Authentication & security](#16-authentication--security)

---

## 1. Quick start

Prerequisite: Docker Desktop. A local JDK and Maven are only needed if you want to run tests or start the app outside Docker.

```bash
cd streaksage
docker compose up -d --build --wait     # builds the app image and waits for every health check
./scripts/happy-flow.sh                 # runs the end-to-end demo shown in section 9
```

| Service | URL | Notes |
|---|---|---|
| StreakSage API | http://localhost:8080/api/v1 | |
| Actuator health | http://localhost:8080/actuator/health | includes DB, Redis, disk |
| Prometheus metrics (raw) | http://localhost:8080/actuator/prometheus | |
| Prometheus | http://localhost:9090 | |
| Grafana | http://localhost:3000 | login `admin` / `admin`, dashboard **StreakSage → Service Overview** |
| MySQL | localhost:**3307** | user/pass `streaksage` / `streaksage` (host port 3307 so it doesn't clash with a local MySQL) |
| Redis | localhost:6379 | |
| Kafka | localhost:9092 | from containers: `kafka:29092` |
| Kafka lag exporter | http://localhost:9308/metrics | |
| **Mailpit** (dev inbox) | http://localhost:8025 | every email the app sends: password-reset links, sign-in codes |
| Mock OAuth provider | http://localhost:8090/default/.well-known/openid-configuration | backs the "Continue with Demo provider" button |

Stop with `docker compose down`. Add `-v` to also wipe data volumes.

**Running the app from your IDE instead:** start only the infrastructure with `docker compose up -d mysql redis kafka`, then run `MYSQL_PORT=3307 mvn spring-boot:run`.

---

## 2. Architecture

```
                         ┌─────────────────────────── StreakSage (Spring Boot) ───────────────────────────┐
                         │                                                                                │
  HTTP client ──────────▶│  Controllers ──▶ Services ──▶ MySQL (write 1 row)                             │
                         │       │              │                                                         │
                         │       │              └─ ApplicationEvent ──(AFTER_COMMIT)──▶ HabitEventProducer ─┼──▶ Kafka topic
                         │       │                                                                        │    "habit-events"
                         │       └── reads ──▶ Redis (streaks, userStats) ──miss──▶ MySQL                 │     (3 partitions,
                         │                         ▲                                                      │      key = habitId)
                         │                         │ @CachePut                                            │          │
                         │   ┌─────────────────────┴──────────────┐                                       │          │
                         │   │ StreakUpdateConsumer  (group 1)    │◀──────────────────────────────────────┼──────────┤
                         │   │ AnalyticsConsumer     (group 2)    │◀──────────────────────────────────────┼──────────┤
                         │   │ EventLogConsumer      (group 3)    │◀──────────────────────────────────────┼──────────┘
                         │   └────────────────────────────────────┘                                       │
                         │                                                                                │
                         │   ArchivalScheduler (cron) ──▶ Kafka "habit-archival-commands" ──▶ ArchivalConsumer
                         │                                                                                │
                         │   Actuator /actuator/prometheus ◀── Prometheus ◀── Grafana                     │
                         └────────────────────────────────────────────────────────────────────────────────┘
```

**The write path** (`POST …/completions`): validate, `INSERT` one row into `habit_completions`, commit, publish `HABIT_COMPLETED`, return `201`. No streak or stats work happens on the HTTP thread, and the Kafka send is asynchronous, so broker latency doesn't add to API latency either.

**The read path** (`GET …/streak`, `GET …/stats`): Redis first. On a miss, read the pre-computed row (`streaks` / `user_stats`), never the raw completion history.

**The async path:** three independent consumer groups read the same topic, and each has its own offset:

| Consumer group | Does | Writes |
|---|---|---|
| `streaksage-streak-updater` | Recomputes the habit's streak (O(1) incremental, or a full rebuild) | `streaks` table + Redis `streaks` cache |
| `streaksage-analytics` | Recomputes the user's statistics. For completions it reacts to `STREAK_UPDATED`, not the raw event (see section 5) | `user_stats` table + Redis `userStats` cache |
| `streaksage-event-logger` | Appends the event to the audit trail (idempotent on `eventId`) | `event_log` table |
| `streaksage-archival` | Moves completions older than 365 days to cold storage and purges old event-log rows | `habit_completions_archive`, `event_log` |

Because the groups are independent, a slow analytics consumer never delays streak updates. The one real dependency (stats include the best streak) is modelled as an explicit event: the streak consumer publishes `STREAK_UPDATED` after committing, and analytics recomputes on that.

---

## 3. Project structure

```
streaksage/
├── pom.xml                         Maven build (Spring Boot 2.7.18, Java 8 target)
├── Dockerfile                      Multi-stage: maven:3.9-temurin-8 build → temurin-8-jre runtime, HEALTHCHECK
├── docker-compose.yml              mysql, redis, kafka, app, kafka-exporter, prometheus, grafana (all health-checked)
├── scripts/
│   └── happy-flow.sh               End-to-end demo against the running stack
├── monitoring/
│   ├── prometheus/prometheus.yml   Scrape config: app (/actuator/prometheus), kafka-exporter
│   └── grafana/
│       ├── provisioning/           Auto-registers the Prometheus datasource + dashboard folder
│       └── dashboards/streaksage-overview.json   Pre-built dashboard (23 panels)
└── src/
    ├── main/java/com/streaksage/
    │   ├── StreakSageApplication.java      @EnableCaching, @EnableScheduling
    │   ├── config/
    │   │   ├── StreakSageProperties.java   Typed `streaksage.*` config (topics, TTLs, archival, back-fill, CORS)
    │   │   ├── KafkaConfig.java            Topic creation, DefaultErrorHandler (3 retries → .DLT topic)
    │   │   ├── CacheConfig.java            Redis caches `streaks` & `userStats` with per-cache TTL + typed JSON
    │   │   ├── ClockConfig.java            Injectable Clock (makes date logic testable)
    │   │   └── WebConfig.java              CORS for the separately hosted UI
    │   ├── security/                       Spring Security + JWT + OAuth + OTP (see section 16)
    │   │   ├── oauth/                      provider registrations, Redis state store, account linking,
    │   │   │                               GitHub verified-email lookup, success/failure redirects, one-time login codes
    │   │   ├── otp/                        OtpService (email sign-in codes), PasswordResetService
    │   │   ├── store/                      ExpiringStore (Redis) + RateLimiter
    │   │   ├── SessionRevoker.java         "log out everywhere" after a password reset
    │   │   ├── UiRedirects.java            allow-list for redirects / email links (no open redirect)
    │   │   ├── SecurityConfig.java         Stateless filter chain, route rules, BCrypt encoder
    │   │   ├── JwtService.java             Issue / validate HS256 tokens (jjwt)
    │   │   ├── JwtAuthenticationFilter.java  Bearer token -> AuthUser principal (no DB hit)
    │   │   ├── TokenDenylist.java          Logout = token id in Redis until it expires
    │   │   ├── OwnershipInterceptor.java   /users/{userId}/** only for that user (or ADMIN)
    │   │   └── JsonSecurityHandlers.java   401/403 as the standard JSON error
    │   ├── mail/MailService.java           async transactional emails (codes, reset links, notices)
    │   ├── controller/                     REST layer: thin, validation + mapping only
    │   │   ├── AuthController.java         register/login, password forgot/reset, otp request/verify,
    │   │   │                               providers, oauth exchange, me, logout
    │   │   ├── UserController.java         /users/{id}, /users/{id}/stats
    │   │   ├── HabitController.java        /users/{id}/habits[/{habitId}[/streak]]
    │   │   ├── CompletionController.java   /users/{id}/habits/{habitId}/completions
    │   │   └── AdminController.java        /admin/archival (manual trigger)
    │   ├── service/
    │   │   ├── UserService.java            register (BCrypt), lookup by username/email
    │   │   ├── AuthService.java            login (constant-time-ish), token issue, logout
    │   │   ├── HabitService.java           CRUD + soft delete; emits HABIT_CREATED/UPDATED/ARCHIVED
    │   │   ├── CompletionService.java      Hot write path; emits HABIT_COMPLETED / COMPLETION_UNDONE
    │   │   ├── StreakService.java          WRITE side of streaks (called by the consumer, @CachePut)
    │   │   ├── StreakQueryService.java     READ side of streaks (@Cacheable + "alive today?" adjustment)
    │   │   ├── StatsService.java           getStats (@Cacheable) / recompute (@CachePut)
    │   │   ├── ArchivalService.java        Batched move-to-archive + event-log purge
    │   │   └── MetricsService.java         Custom Micrometer counters/timers (streaksage_*)
    │   ├── streak/
    │   │   ├── StreakCalculator.java       Pure streak math (incremental + full + effective-today)
    │   │   └── StreakState.java            Immutable result value
    │   ├── kafka/
    │   │   ├── event/                      HabitEvent, HabitEventType, ArchivalCommand (message payloads)
    │   │   ├── producer/HabitEventProducer.java    @TransactionalEventListener(AFTER_COMMIT) → KafkaTemplate
    │   │   └── consumer/                   StreakUpdate-, Analytics-, EventLog-, Archival-Consumer
    │   ├── scheduler/ArchivalScheduler.java  Nightly cron → publishes an ArchivalCommand
    │   ├── entity/                         JPA entities: User, Habit, HabitCompletion, Streak, UserStats, EventLog
    │   ├── repository/                     Spring Data repos + native optimized queries & projections
    │   ├── dto/                            Request/response objects + StreakSnapshot (cached form)
    │   └── exception/                      NotFound/Conflict/BadRequest + GlobalExceptionHandler → ApiError JSON
    ├── main/resources/
    │   ├── application.yml                 All config, every infra endpoint overridable via env vars
    │   └── db/migration/
    │       ├── V1__init_schema.sql         Flyway: the full schema
    │       ├── V2__authentication.sql      password_hash + role on users
    │       └── V3__oauth_otp_password_reset.sql   email_verified + user_identities
    └── test/java/com/streaksage/
        ├── streak/StreakCalculatorTest.java   9 tests: runs, gaps, idempotency, back-fill, "alive today"
        ├── service/StreakServiceTest.java     incremental vs full-recompute path
        └── security/                          JwtService (5), Ownership (3), UiRedirects (2),
                                               OtpService (6), PasswordReset (3), OAuthAccountService (4)
```

**Layering rule:** controller → service → repository. Controllers never call repositories. Consumers call services, and the services own transactions and cache annotations.

---

## 4. Database schema

Flyway owns the schema (`ddl-auto: none`), in [V1__init_schema.sql](src/main/resources/db/migration/V1__init_schema.sql).

```
users 1───* habits 1───* habit_completions          (hot, append-mostly)
  │            │
  │            └──1 streaks                          (pre-computed, 1 row per habit)
  └──1 user_stats                                    (pre-computed, 1 row per user)

event_log                    (append-only audit trail of every Kafka event)
habit_completions_archive    (cold storage for completions older than the retention window)
```

| Table | Key columns | Indexes, and the query each one serves |
|---|---|---|
| `users` | `id`, `username`, `email`, `timezone` | unique `username`, unique `email` |
| `habits` | `id`, `user_id`, `name`, `status` (ACTIVE/ARCHIVED), `archived_at` | `(user_id, status)`: "list my active habits", habit counts |
| `habit_completions` | `habit_id`, `user_id` (denormalized), `completion_date` (user's local date), `note` | **unique `(habit_id, completion_date)`**: one completion per day *and* the per-habit history scan · `(user_id, completion_date)`: per-user 7/30-day counts · `(completion_date)`: archival scan |
| `streaks` | PK `habit_id`, `current_streak`, `longest_streak`, `streak_start_date`, `last_completed_date`, `version` | `(user_id)`: per-user best/active streak aggregate |
| `user_stats` | PK `user_id`, totals, 7d/30d counts, `completion_rate_30d`, `best_streak`, `active_streaks` | PK lookup only |
| `event_log` | `event_id` (UUID), `event_type`, `user_id`, `habit_id`, `payload` (JSON), `occurred_at` | **unique `event_id`** (idempotent consumer) · `(user_id, occurred_at)`: per-user activity history · `(occurred_at)`: purge |
| `habit_completions_archive` | same as completions + `archived_at` | `(habit_id, completion_date)`, `(user_id, completion_date)` |

**Query optimizations:**
- **One scan instead of three:** `HabitCompletionRepository.countCompletions` gets total, last-7-day and last-30-day counts in a single `COUNT` / `SUM(CASE…)` pass over the `(user_id, completion_date)` index.
- **`user_id` is denormalized onto completions,** so per-user statistics never need a join through `habits`.
- **Streak aggregates come from the small `streaks` table,** never from raw completions: `MAX(longest_streak)` plus a count of streaks still alive.
- **The unique key `(habit_id, completion_date)` does three jobs:** it enforces one completion per day, serves history range scans, and catches concurrent duplicate POSTs, which become HTTP 409.
- **`streaks.version` gives optimistic locking** as a second line of defense behind Kafka's per-partition ordering.

---

## 5. Kafka design

| Topic | Partitions | Key | Payload |
|---|---|---|---|
| `habit-events` | 3 | `habitId` | `HabitEvent {eventId, type, userId, habitId, completionDate, occurredAt}` |
| `habit-archival-commands` | 1 | `commandId` | `ArchivalCommand {completionCutoff, eventLogCutoff}` |
| `habit-events.DLT`, `habit-archival-commands.DLT` | 3 / 1 | same | records that failed after retries |

Event types: `HABIT_CREATED`, `HABIT_UPDATED`, `HABIT_ARCHIVED`, `HABIT_COMPLETED`, `COMPLETION_UNDONE`, and `STREAK_UPDATED` (emitted by the streak consumer).

**Event chain for a completion:**
```
API ─▶ HABIT_COMPLETED ─┬─▶ streak-updater ─(commit streak)─▶ STREAK_UPDATED ─┬─▶ analytics (recompute stats)
                        ├─▶ event-logger                                      └─▶ event-logger
                        └─▶ analytics: ignored (waits for STREAK_UPDATED)
```
Why the extra hop? Stats include `bestStreak` and `activeStreaks`, which are read from the `streaks` table. If analytics ran directly on `HABIT_COMPLETED`, it would race the streak consumer and could cache a stale best streak. An earlier version had exactly this bug: after an undo, stats showed a best streak of 3 while the habit showed 1.

**Guarantees and how they are achieved:**

- **The DB is never ahead of Kafka by a phantom event.** Services publish a Spring `ApplicationEvent`, and `HabitEventProducer` is a `@TransactionalEventListener(phase = AFTER_COMMIT)`, so an event is sent only if the MySQL transaction committed.
- **Events for one habit are processed in order.** The key is `habitId`, so all events of a habit land in the same partition.
- **Producers are durable.** `acks=all`, `enable.idempotence=true`, and 3 retries.
- **Consumers are at-least-once and idempotent.** Offsets are committed per record (`ack-mode: record`) after processing, so duplicate deliveries are harmless: the streak update is a no-op for a date it already counted, stats are a full recompute, and the event log has a unique `event_id`.
- **A bad message can't block a partition.** `DefaultErrorHandler` retries 3× at 1-second intervals, then `DeadLetterPublishingRecoverer` parks the record on `<topic>.DLT`.
- **Archival runs off the request path and never overlaps itself.** It runs in a consumer with one partition and concurrency 1.

> Known gap: if the app crashes *between* the DB commit and the Kafka send, that event is lost. Production hardening would be the **transactional outbox pattern**: write the event to an `outbox` table in the same transaction and let a relay or Debezium publish it.

---

## 6. Redis caching strategy

| Cache | Key | Value | TTL | Written by | Read by |
|---|---|---|---|---|---|
| `streaks` | `streaksage:streaks::{habitId}` | `StreakSnapshot` (stored streak + user timezone) | 6 h | `StreakService.apply` (`@CachePut`) | `StreakQueryService.snapshot` (`@Cacheable`) |
| `userStats` | `streaksage:userStats::{userId}` | `UserStatsResponse` | 1 h | `StatsService.recompute` (`@CachePut`) | `StatsService.getStats` (`@Cacheable`) |

**Why the hit ratio is high:**

1. **Write-through from the consumers, not invalidate-on-write.** After every event, the consumer *puts* the fresh value into Redis. The next API read is therefore a hit, rather than a miss followed by a DB read, which is what cache eviction would cause.
2. **Cached values never go stale at midnight.** A streak that was 5 yesterday is 0 today if the user missed a day. Instead of caching "today's" value, the cache stores the raw run length plus `lastCompletedDate`, and `StreakCalculator.effectiveCurrentStreak` decides at read time whether the streak is still alive. Nothing has to be evicted when the date changes.
3. **The ownership check runs on the cached value.** `GET /users/{u}/habits/{h}/streak` compares `snapshot.userId` with `u`, so verifying ownership costs no extra MySQL query.
4. **Values are typed JSON** (one `Jackson2JsonRedisSerializer` per cache), so the cache stays readable in `redis-cli` and needs no Java-serialization coupling.
5. **Redis runs with `maxmemory 256mb` and `allkeys-lru`,** so it degrades gracefully under memory pressure.

**How to measure it:** `spring.cache.redis.enable-statistics=true` exports `cache_gets_total{cache, result="hit|miss"}`. The Grafana **Cache hit ratio** panel computes:

```promql
sum(rate(cache_gets_total{result="hit"}[5m])) / sum(rate(cache_gets_total[5m]))
```

For a sustained read workload such as polling streaks and stats, every request after the first one per key is served from Redis. The miss count is the number of MySQL reads that actually happened, so `hits / (hits + misses)` is the share of read queries the cache saved. Run `./scripts/happy-flow.sh` a few times and watch the panel.

---

## 7. Streak algorithm

Implemented in [StreakCalculator.java](src/main/java/com/streaksage/streak/StreakCalculator.java). Habits are **daily**, and "a day" means the **user's local date** (from `users.timezone`).

Stored per habit: `current_streak` (the length of the run that ends at `last_completed_date`), `longest_streak`, `streak_start_date`, `last_completed_date`.

| Incoming event | Condition | Action | Cost |
|---|---|---|---|
| `HABIT_COMPLETED(d)` | no previous completion | current = 1, start = d | O(1) |
| | d == last | no-op (duplicate delivery) | O(1) |
| | d == last + 1 | current += 1, longest = max | O(1) |
| | d > last + 1 (missed days) | current = 1, start = d | O(1) |
| | d < last (**back-fill**) | full rebuild from history: a past day can join two runs | O(n) |
| `COMPLETION_UNDONE(d)` | always | full rebuild from history | O(n) |

The full rebuild reads `habit_completions UNION habit_completions_archive`, so archiving old data never shrinks `longest_streak`.

**At read time:** `effectiveCurrent = lastCompleted >= today - 1 ? current : 0`. The response also includes `completedToday` and `atRisk` (done yesterday but not yet today).

The metric `streaksage_streak_path_total{path="incremental|full"}` shows how often the cheap path is taken.

---

## 8. REST API

Base path: `/api/v1`. All bodies are JSON. **Every endpoint except register/login needs `Authorization: Bearer <token>`**, and `/users/{userId}/**` is only accessible to that user (else 403). Errors use a consistent shape:

```json
{"timestamp":"…","status":409,"error":"Conflict","message":"Habit 1 already completed on 2026-12-07","path":"…","details":[]}
```

| Method | Path | Body | Success | Errors | Notes |
|---|---|---|---|---|---|
| POST | `/auth/register` | `{username, email, password, timezone?}` | 201 `{token, expiresAt, user}` | 400, 409 | **public**; password 8–72 chars; logs the new user in |
| POST | `/auth/login` | `{login, password}` | 200 `{token, expiresAt, user}` | 400, 401 | **public**; `login` = username or email |
| GET | `/auth/me` | | 200 | 401 | current user (UI uses it to restore a session) |
| POST | `/auth/logout` | | 204 | 401 | revokes the presented token |
| POST | `/auth/password/forgot` | `{email}` | 202 | 400 | **public**; always 202; emails a single-use reset link |
| POST | `/auth/password/reset` | `{token, password}` | 200 `{token, …}` | 400 | **public**; sets the password, signs out all other sessions, logs in |
| POST | `/auth/otp/request` | `{email}` | 202 | 400 | **public**; always 202; emails a 6-digit code |
| POST | `/auth/otp/verify` | `{email, code}` | 200 `{token, …}` | 400, 401 | **public**; passwordless sign-in |
| GET | `/auth/providers` | | 200 `[{id, name, authorizationUrl}]` | | **public**; OAuth providers configured on this server |
| GET | `/oauth2/authorization/{id}?redirect_uri=&tz=` | | 302 | | **public**; browser navigation, starts the OAuth login |
| POST | `/auth/oauth/exchange` | `{code}` | 200 `{token, …}` | 401 | **public**; swaps the one-time code from the OAuth redirect for a JWT |
| GET | `/users/{userId}` | | 200 | 401, 403, 404 | |
| GET | `/users/{userId}/stats` | | 200 | 401, 403, 404 | **Redis-cached** |
| POST | `/users/{userId}/habits` | `{name, description?}` | 201 | 400, 404 | emits `HABIT_CREATED` |
| GET | `/users/{userId}/habits?status=ACTIVE\|ARCHIVED` | | 200 | 404 | |
| GET | `/users/{userId}/habits/{habitId}` | | 200 | 404 | |
| PUT | `/users/{userId}/habits/{habitId}` | `{name, description?}` | 200 | 400, 404 | emits `HABIT_UPDATED` |
| DELETE | `/users/{userId}/habits/{habitId}` | | 200 | 404 | **soft delete** (archive); history is kept |
| GET | `/users/{userId}/habits/{habitId}/streak` | | 200 | 404 | **Redis-cached** |
| POST | `/users/{userId}/habits/{habitId}/completions` | `{date?, note?}` (body optional) | 201 | 400 (future / archived / beyond back-fill window), 404, 409 (already done) | date defaults to *today in the user's TZ*; emits `HABIT_COMPLETED` |
| DELETE | `/users/{userId}/habits/{habitId}/completions/{yyyy-MM-dd}` | | 204 | 404 | undo; emits `COMPLETION_UNDONE` |
| GET | `/users/{userId}/habits/{habitId}/completions?from=&to=&page=&size=` | | 200 | 400, 404 | default range: last 90 days; size capped at 200 |
| POST | `/admin/archival` | | 202 | 401, 403 | **ADMIN only**; runs the nightly archival job now |

> Authentication and authorization are described in [section 16](#16-authentication--security).

---

## 9. Happy flow, step by step

**Scenario:** Asha (timezone `Asia/Kolkata`) starts a "Read 20 pages" habit. She logs the two days she already did, then today's reading, and checks her streak and stats.

### Sequence

```
Client            API (Spring)                 MySQL           Kafka "habit-events"        Consumers                       Redis
  │ POST /users ───▶│ insert users ─────────────▶│                                                                          │
  │◀── 201 {id:1} ──│                            │                                                                          │
  │ POST /habits ──▶│ insert habits ────────────▶│                                                                          │
  │                 │ commit ── AFTER_COMMIT ─────────────────▶ HABIT_CREATED(key=1) ──▶ analytics: recompute stats ────▶ PUT userStats::1
  │◀── 201 {id:1} ──│                            │                                    event-logger: insert event_log       │
  │ POST /completions {date: D-2}               │                                                                          │
  │                 │ validate, insert ─────────▶│                                                                          │
  │                 │ commit ── AFTER_COMMIT ─────────────────▶ HABIT_COMPLETED(D-2)                                       │
  │◀── 201 (≈14ms) ─│   (no streak work here)    │                       ├──▶ streak-updater: incremental → 1 ─────────▶ PUT streaks::1
  │                 │                            │                       ├──▶ ... STREAK_UPDATED ─▶ analytics: recompute ─▶ PUT userStats::1
  │                 │                            │                       └──▶ event-logger: append                          │
  │ … same for D-1 (streak → 2) and today (streak → 3) …                                                                  │
  │ GET /streak ───▶│ @Cacheable ───────────────────────────────────────────────────────────────────────────── HIT ───▶ │
  │◀── 200 {currentStreak:3, completedToday:true} (no MySQL query)                                                         │
  │ GET /stats ────▶│ @Cacheable ───────────────────────────────────────────────────────────────────────────── HIT ───▶ │
  │◀── 200 {totalCompletions:3, bestStreak:3, …}                                                                           │
```

### What happens, request by request

> Since authentication was added, step 1 is `POST /auth/register`, which returns a token, and every later call sends `-H "Authorization: Bearer $TOKEN"`. [scripts/happy-flow.sh](scripts/happy-flow.sh) does this, and also checks 401 without a token, 403 on another user's data, and that logout revokes the token.

**1. Register (and receive a token)**
```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/register -H 'Content-Type: application/json' \
  -d '{"username":"asha","email":"asha@example.com","password":"s3cret-pass","timezone":"Asia/Kolkata"}' \
  | sed -E 's/.*"token":"([^"]+)".*/\1/')
```
```json
{"token":"eyJhbGciOiJIUzI1NiJ9…","tokenType":"Bearer","expiresAt":"…","user":{"id":1,"username":"asha","email":"asha@example.com","timezone":"Asia/Kolkata","role":"USER","createdAt":"…"}}
```
Add `-H "Authorization: Bearer $TOKEN"` to every request below. `UserService` hashes the password with BCrypt and checks that the username and email are unique and that the timezone is valid, then inserts the row. The timezone matters later: it defines what "today" means for her streaks.

**2. Create the habit**
```bash
curl -X POST localhost:8080/api/v1/users/1/habits -H 'Content-Type: application/json' \
  -d '{"name":"Read 20 pages","description":"Every evening"}'
```
```json
{"id":1,"userId":1,"name":"Read 20 pages","description":"Every evening","status":"ACTIVE","createdAt":"…","archivedAt":null}
```
The service inserts the `habits` row. After commit, `HABIT_CREATED` goes to Kafka. The analytics consumer writes the first `user_stats` row (`totalHabits=1`) and puts it into Redis, and the event logger appends it to `event_log`.

**3. Log completions: two back-filled days, then today**
```bash
curl -X POST localhost:8080/api/v1/users/1/habits/1/completions -H 'Content-Type: application/json' -d '{"date":"2026-12-05"}'
curl -X POST localhost:8080/api/v1/users/1/habits/1/completions -H 'Content-Type: application/json' -d '{"date":"2026-12-06"}'
curl -X POST localhost:8080/api/v1/users/1/habits/1/completions -H 'Content-Type: application/json' -d '{"note":"Finished chapter 3"}'
```
```json
{"id":3,"habitId":1,"completionDate":"2026-12-07","completedAt":"2026-12-07T08:00:50.562Z","note":"Finished chapter 3"}
```
For each request, `CompletionService.complete` does the following:
1. Loads the habit and checks that it belongs to user 1 and is `ACTIVE`.
2. Works out the date: `today` in Asia/Kolkata when no date is given. It rejects future dates and dates outside the 30-day back-fill window.
3. Checks the unique `(habit_id, completion_date)` key, inserts the row and commits.
4. Fires `HABIT_COMPLETED` after commit and returns **201 immediately**: about 14 ms in the demo run.

Then, asynchronously, each event reaches the three consumer groups:
- **streak-updater:** `StreakCalculator.applyCompletion` takes the O(1) path each time (12-05 → 1, 12-06 → 2, 12-07 → 3), saves the `streaks` row (optimistic `version` 0 → 2), and `@CachePut` writes `streaksage:streaks::1` to Redis.
- **analytics:** on the `STREAK_UPDATED` that follows, recomputes `user_stats` with one index-range count query plus one aggregate over `streaks`, and `@CachePut` writes `streaksage:userStats::1`.
- **event-logger:** appends to `event_log`.

**4. A duplicate is rejected**
```bash
curl -X POST localhost:8080/api/v1/users/1/habits/1/completions -H 'Content-Type: application/json' -d '{}'
# → 409 {"message":"Habit 1 already completed on 2026-12-07", …}
```

**5. Read the streak (from Redis)**
```bash
curl localhost:8080/api/v1/users/1/habits/1/streak
```
```json
{"habitId":1,"currentStreak":3,"longestStreak":3,"streakStartDate":"2026-12-05","lastCompletedDate":"2026-12-07","completedToday":true,"atRisk":false}
```
`StreakQueryService` reads `StreakSnapshot` from Redis, checks ownership against the cached `userId`, and applies the "alive today?" rule in the user's timezone. **No MySQL query.**

**6. Read the stats (from Redis)**
```bash
curl localhost:8080/api/v1/users/1/stats
```
```json
{"userId":1,"totalHabits":1,"activeHabits":1,"totalCompletions":3,"completionsLast7d":3,"completionsLast30d":3,"completionRate30d":100.00,"bestStreak":3,"activeStreaks":1,"computedAt":"…"}
```

**7. Verify the async side effects**
```bash
docker compose exec redis redis-cli --scan --pattern 'streaksage:*'
#   streaksage:streaks::1
#   streaksage:userStats::1
docker compose exec mysql mysql -ustreaksage -pstreaksage streaksage -e "SELECT event_type, habit_id FROM event_log"
#   HABIT_CREATED 1 | HABIT_COMPLETED 1 | STREAK_UPDATED 1 | HABIT_COMPLETED 1 | STREAK_UPDATED 1 | …
curl -s localhost:9308/metrics | grep kafka_consumergroup_lag_sum
#   …streaksage-analytics… 0   …streaksage-event-logger… 0   …streaksage-streak-updater… 0
```

**Bonus: undo.** `DELETE …/completions/2026-12-06` returns 204. `COMPLETION_UNDONE` triggers a **full** rebuild, because removing a middle day splits the run, and the streak becomes `currentStreak: 1, longestStreak: 1`. The `streaksage_streak_path_total{path="full"}` counter goes up by 1.

The whole flow is scripted in [scripts/happy-flow.sh](scripts/happy-flow.sh). Each run creates a fresh user, so it can be re-run any number of times.

---

## 10. Observability

**Actuator endpoints:** `/actuator/health` (with `liveness` / `readiness` probes, used by the Docker health check), `/actuator/metrics`, `/actuator/prometheus`, `/actuator/caches`.

All metrics are tagged `application="streaksage"`. HTTP request timings publish histograms plus SLO buckets (50/100/250/500 ms, 1 s), so p95 and p99 can be computed in Prometheus.

**Grafana dashboard: "StreakSage – Service Overview"** (auto-provisioned):

| Row | Panels | Key metric(s) |
|---|---|---|
| Overview | Cache hit ratio, API p95, total consumer lag, 5xx ratio | stat panels with thresholds (hit ratio is green at ≥ 90%) |
| API latency | request rate, p95 and p99 per endpoint | `http_server_requests_seconds_*` |
| Redis cache | hit ratio per cache, hits/misses/puts | `cache_gets_total`, `cache_puts_total` |
| Kafka | consumer lag per group, events published/consumed, p95 streak-update & stats-recompute time | `kafka_consumergroup_lag` (kafka-exporter), `streaksage_events_*`, `streaksage_streak_update_seconds` |
| JVM | heap used/committed/max, GC pause time, threads, CPU | `jvm_memory_*`, `jvm_gc_pause_seconds`, `process_cpu_usage` |
| MySQL pool | HikariCP active/idle/pending/max, acquire time | `hikaricp_connections_*` |

**Custom business metrics** (from [MetricsService.java](src/main/java/com/streaksage/service/MetricsService.java)):

| Metric | Meaning |
|---|---|
| `streaksage_events_published_total{type,result}` | Kafka sends, split into success and failure |
| `streaksage_events_consumed_total{consumer,type}` | events processed per consumer group |
| `streaksage_streak_update_seconds` | time to apply one event to a streak (histogram) |
| `streaksage_stats_recompute_seconds` | time to recompute a user's stats (histogram) |
| `streaksage_streak_path_total{path}` | incremental vs full streak computations |
| `streaksage_archival_rows_total{table}` | rows archived or purged |

**Consumer lag** comes from `danielqsj/kafka-exporter`, which reads committed group offsets from the broker. That is more accurate than client-side lag, and it keeps working while the app is down.

---

## 11. Configuration

Every infrastructure endpoint can be set through an environment variable (defaults are for local runs):

| Env var | Default | Used for |
|---|---|---|
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` / `MYSQL_USER` / `MYSQL_PASSWORD` | `localhost` / `3306` / `streaksage` / `streaksage` / `streaksage` | datasource |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | cache |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka |
| `JWT_SECRET` | dev-only key in `application.yml` | **base64 HMAC key, ≥ 32 bytes. Set it in every real deployment** (`openssl rand -base64 48`) |
| `JWT_TTL` | `12h` | access-token lifetime |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | – | enables "Continue with Google" |
| `GITHUB_CLIENT_ID` / `GITHUB_CLIENT_SECRET` | – | enables "Continue with GitHub" |
| `OAUTH_DEMO_ENABLED` | `false` (`true` in compose) | the local mock OIDC provider |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USERNAME` / `SMTP_PASSWORD` / `SMTP_AUTH` / `SMTP_STARTTLS` | `localhost` / `1025` / – / – / `false` / `false` | outgoing mail (compose: Mailpit) |
| `MAIL_FROM` | `StreakSage <no-reply@streaksage.local>` | sender address |
| `UI_BASE_URL` | `http://localhost:3001` | base for links in emails, and the default OAuth return page |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:4173,http://localhost:3001` | browser origins allowed to call `/api/**` (the separately hosted UI) |
| `MYSQL_HOST_PORT`, `REDIS_HOST_PORT`, `APP_HOST_PORT`, `PROMETHEUS_HOST_PORT`, `GRAFANA_HOST_PORT` | 3307, 6379, 8080, 9090, 3000 | host ports in `docker-compose.yml` |

App-specific settings live under `streaksage.*` in [application.yml](src/main/resources/application.yml):

| Property | Default | Meaning |
|---|---|---|
| `streaksage.kafka.partitions` | 3 | partitions of `habit-events` (upper bound on consumer parallelism) |
| `streaksage.cache.streak-ttl` / `stats-ttl` | 6h / 1h | Redis TTLs (a safety net, since values are refreshed by `@CachePut`) |
| `streaksage.completion.max-backfill-days` | 30 | how far back a completion may be logged |
| `streaksage.archival.cron` | `0 30 2 * * *` (UTC) | nightly archival trigger |
| `streaksage.archival.completion-retention-days` | 365 | completions older than this move to the archive table |
| `streaksage.archival.event-log-retention-days` | 90 | event-log rows older than this are deleted |
| `streaksage.archival.batch-size` | 1000 | rows per archival transaction |

---

## 12. Testing

```bash
mvn test
```

- `StreakCalculatorTest` (9 tests): first completion, consecutive days, gaps, same-day idempotency, back-fill detection, runs computed from history, a back-fill that bridges two runs, empty history, and the "alive today / yesterday / broken" rule.
- `StreakServiceTest` (2 tests): checks that the incremental path never touches history, and that undo rebuilds the streak from history correctly.
- `JwtServiceTest` (5): round trip, expiry, wrong key, tampering, short-secret fail-fast.
- `OwnershipInterceptorTest` (3): owner allowed, other user forbidden, admin allowed.

The build targets **Java 8 bytecode** and also builds on modern JDKs (tested on JDK 23). A Maven profile adds `--release 8` on JDK 9+, and Lombok is declared as an explicit annotation processor because JDK 23 no longer runs processors implicitly. The Docker image builds and runs on Temurin 8.

---

## 13. Design decisions & trade-offs

| Decision | Why | Trade-off |
|---|---|---|
| Async streaks and stats via Kafka | Keeps the write API to one INSERT, and slow analytics can't hurt latency | **Eventual consistency:** a streak read in the first ~100 ms after a completion can be one step behind |
| `AFTER_COMMIT` publish | Never emits events for rolled-back writes | A crash between commit and send loses the event (fix: outbox pattern) |
| Key = `habitId` | Per-habit ordering means the incremental streak math is safe | A single extremely hot habit maps to one partition (not a real concern for habits) |
| Separate consumer groups | Independent progress, failure isolation, separate lag visibility | Each event is read 3 times (cheap) |
| `@CachePut` from consumers (write-through) | Reads hit right after a write, no thundering herd | Cache writes happen even if nobody reads that key |
| Cache stores the raw run, not "today's streak" | No midnight invalidation, valid across timezones | A tiny bit of computation on every read |
| Soft-delete habits | History and streaks stay available for stats | Archived rows stay in the hot table until the archival job |
| Denormalized `user_id` on completions | Per-user stats need no join | One more column to keep consistent (set once at insert) |
| Stats = full recompute per event | Simple and idempotent | O(habits) per event. At scale, debounce per user or use incremental counters |
| Nightly archival via a Kafka command | The scheduler thread does no heavy work, and runs can't overlap (1 partition, concurrency 1) | With multiple app instances the cron fires on each one: add ShedLock |
| Daily habits only | Keeps the streak semantics crisp | Weekly or N-times-per-week habits would need a period-based calculator |

**Possible next steps:** transactional outbox, refresh tokens / httpOnly cookies, login rate limiting, weekly habits, Testcontainers integration tests, ShedLock for the scheduler, per-user debounce in the analytics consumer, Redis Sentinel/Cluster, and Kafka replication factor 3.

---

## 14. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `bind: address already in use` on 3306/6379/9092 | Something local already uses that port. Override it, e.g. `MYSQL_HOST_PORT=3308 docker compose up -d` |
| App exits with `Access denied for user 'streaksage'` | An old `mysql-data` volume with different credentials is being reused. This project uses the compose name `streaksage-platform`; if you changed it, run `docker compose down -v` (this **deletes** that DB data) |
| `Unsupported Database: MySQL 8.0` | `flyway-mysql` is missing from the classpath (it's in the pom; rebuild with `docker compose build app`) |
| Streak/stats not updated | Check consumer lag (`curl localhost:9308/metrics \| grep lag`) and the app logs, and look for records on `habit-events.DLT` |
| Grafana panels empty | Wait about 30 s for two scrapes, and confirm targets are UP at http://localhost:9090/targets |

---

## 15. Frontend (separate repo folder)

The UI is **not** part of this service. It lives in [`../streaksage-ui`](../streaksage-ui) (React 18 + Redux Toolkit + TypeScript + Vite) and is built, versioned and hosted on its own:

```bash
cd ../streaksage-ui
npm install && npm run dev                                   # http://localhost:5173
# or as a container:
docker build -t streaksage-ui . && docker run -d -p 3001:80 -e API_BASE_URL=http://localhost:8080 streaksage-ui
```

The only coupling is HTTP. The UI is pointed at the API with `API_BASE_URL` (runtime) or `VITE_API_BASE_URL` (build time), and this backend lets the UI's origin in through `CORS_ALLOWED_ORIGINS` ([WebConfig.java](src/main/java/com/streaksage/config/WebConfig.java)). See the UI's README for hosting options.

---

## 16. Authentication & security

**Model:** stateless JWT bearer tokens (HS256, signed with `JWT_SECRET`, 12 h lifetime by default). Passwords are hashed with **BCrypt** (cost 10).

```
POST /auth/register | /auth/login ──▶ { token, expiresAt, user }
every other request ──▶ Authorization: Bearer <token>
        │
        ▼
JwtAuthenticationFilter ── signature + expiry + issuer valid? ── jti in Redis denylist? ──▶ AuthUser principal
        │                                                                             (built from claims, no MySQL query)
        ▼
SecurityConfig rules ──▶ OwnershipInterceptor (/users/{userId}/** must be *your* id) ──▶ controller
```

| Concern | How it's handled |
|---|---|
| **Who can call what** | public: `POST /auth/register`, `POST /auth/login`, `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus` · **ADMIN**: `/api/v1/admin/**`, other `/actuator/**` · everything else: any logged-in user |
| **Horizontal access** (user A reading user B) | `OwnershipInterceptor` compares the `{userId}` path variable with the token's subject. Mismatch → **403** (admins exempt). One central check instead of one per controller. |
| **Logout** | `POST /auth/logout` stores the token's `jti` in Redis (`streaksage:auth:revoked:<jti>`) with a TTL equal to the token's remaining lifetime, so the denylist cleans itself up |
| **Expired / revoked / tampered token** | treated as anonymous → **401** with the standard JSON error |
| **User enumeration** | the same message for an unknown user and a wrong password (*"Invalid username/email or password"*). BCrypt still runs against a dummy hash for unknown users, so response time doesn't reveal which accounts exist |
| **Password rules** | 8–72 characters (BCrypt ignores bytes beyond 72). Username: letters, digits, `. _ -` |
| **CSRF** | disabled on purpose: no cookies are used, and the token travels in a header the browser never attaches automatically |
| **CORS** | only `CORS_ALLOWED_ORIGINS` may call `/api/**` from a browser |
| **Secrets** | `JWT_SECRET` must be ≥ 256 bits; the app **refuses to start** with a shorter or empty key |
| **Metrics** | `streaksage_auth_total{event="register|login|login_failed|logout|otp_login|password_reset|oauth_login|oauth_rejected|oauth_failed"}`, useful for alerting on brute-force attempts |

**Roles:** new accounts are `USER`. To make an admin:
```bash
docker compose exec mysql mysql -ustreaksage -pstreaksage streaksage -e "UPDATE users SET role='ADMIN' WHERE username='asha'"
```
(the user must log in again, because the role is a claim in the token).

**Existing accounts:** users created before authentication existed have no password (`password_hash IS NULL`) and cannot log in. Register a new account instead.

### Ways to sign in

| Method | Flow | Proves email? |
|---|---|---|
| Password | `POST /auth/login` | no |
| **One-time code** | `POST /auth/otp/request` → email with a 6-digit code → `POST /auth/otp/verify` | yes |
| **OAuth** (Google, GitHub, Demo) | browser → `/oauth2/authorization/{id}` → provider → `/login/oauth2/code/{id}` → UI `/oauth/callback?code=…` → `POST /auth/oauth/exchange` | yes, if the provider says the email is verified |
| **Password reset link** | `POST /auth/password/forgot` → email link → UI `/reset-password?token=…` → `POST /auth/password/reset` | yes |

All of them end the same way: a StreakSage JWT, so everything after login (ownership checks, logout, caching) is identical.

### OAuth (Google, GitHub, …)

```
UI ──(full-page nav)──▶ GET /oauth2/authorization/google?redirect_uri=<ui>/oauth/callback&tz=Asia/Kolkata
                         │  Spring builds state + nonce/PKCE; RedisAuthorizationRequestRepository stores it
                         │  in Redis under the state (10 min). No HTTP session, so any instance can finish it.
                         ▼
                      Google login & consent
                         ▼
GET /login/oauth2/code/google?code=…&state=…   Spring swaps the code for tokens and validates the ID token
                         │  OAuthAccountService: identity known? → that user
                         │                       verified email matches a user? → link the identity
                         │                       else → create a user (no password)
                         ▼
302 → <ui>/oauth/callback?code=<one-time code, 60 s, single use>
UI ──POST /auth/oauth/exchange {code}──▶ { JWT, user }        (the JWT never appears in a URL)
```

**Security decisions:**
- **Never link on an unverified email.** Otherwise someone could register the victim's address at a careless provider and take over the account. GitHub doesn't report verification on `/user`, so `GithubAwareOAuth2UserService` reads the primary *verified* address from `/user/emails`.
- **No open redirect.** `redirect_uri` must be on an allowed origin (`CORS_ALLOWED_ORIGINS` or `UI_BASE_URL`); anything else falls back to `UI_BASE_URL`.
- **Identities are keyed by the provider's stable subject id** (`user_identities.provider + provider_user_id`), not by email, because emails can change.
- **Provider access tokens are discarded** (`NoOpAuthorizedClientRepository`). We only need to know who the user is.
- **Accounts created through OAuth have no password.** They can add one with "forgot password", and every login method keeps working afterwards.

**Turning on real providers:**

| Provider | Where | Redirect URI to register |
|---|---|---|
| Google | Google Cloud Console → APIs & Services → Credentials → OAuth client ID (Web application) | `http://localhost:8080/login/oauth2/code/google` |
| GitHub | GitHub → Settings → Developer settings → OAuth Apps → New | `http://localhost:8080/login/oauth2/code/github` |

```bash
export GOOGLE_CLIENT_ID=… GOOGLE_CLIENT_SECRET=… GITHUB_CLIENT_ID=… GITHUB_CLIENT_SECRET=…
docker compose up -d app        # the buttons appear automatically (GET /auth/providers)
```
In production, use your public API host in the redirect URI. Behind a proxy, `server.forward-headers-strategy=framework` makes Spring build it from `X-Forwarded-*`. Adding another provider (Microsoft, GitLab…) means one registration in `OAuthClientConfig` plus two env vars.

**Local demo provider:** Compose runs `navikt/mock-oauth2-server`. Its login page accepts any username and a claims JSON, for example `{"email":"me@example.com","email_verified":true,"name":"Me"}`. Setting `email_verified` to `false` shows the refusal path.

### One-time code sign-in (OTP)

- 6 random digits (`SecureRandom`). Only `SHA-256(email:code)` is stored in Redis, for 10 minutes.
- **At most 5 wrong guesses per code**, then the code is burned. **At most 3 codes per address per 10 minutes.**
- Codes are compared in constant time and work once.
- Known and unknown addresses get the same `202`, and the email is sent asynchronously, so neither the response nor its timing reveals whether an account exists.

### Forgot / reset password

- `POST /auth/password/forgot` emails a link containing a **256-bit random token** (only its hash is stored, for 30 minutes, single use). Rate limit: 3 per address per 30 minutes. The response is always the same `202`.
- The link's base is the caller's `Origin` (if allowed) or `UI_BASE_URL`, so dev (`:5173`) and Docker (`:3001`) both get working links.
- `POST /auth/password/reset` sets the new password, marks the email verified, and **signs out every existing session**: a per-user "minimum issued-at" in Redis that the JWT filter checks. It then sends a "your password was changed" email and logs in the current browser.

### Email

`MailService` sends multipart (text + HTML) emails `@Async`. In dev, **Mailpit** catches them at http://localhost:8025. In production, set the `SMTP_*` variables for a relay such as SES, SendGrid, Postmark or Mailgun. An SMTP outage never marks the API unhealthy (`management.health.mail.enabled=false`). Codes and links are deliberately **not** sent through Kafka, because they would sit in the topic log for its whole retention period.

**Known limitations / next steps:** no refresh tokens (re-login after 12 h); the UI stores the token in `localStorage`, so an XSS bug could steal it (alternative: an httpOnly cookie + CSRF token); password login has no rate limit or lockout yet (OTP and reset requests do); no "unlink provider" or "change email" screens; OTP sign-in works only for existing accounts, not as passwordless sign-up.
