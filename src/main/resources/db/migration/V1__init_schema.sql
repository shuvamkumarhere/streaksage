-- =====================================================================
-- StreakSage schema
--   users -> habits -> habit_completions
--                  \-> streaks (1:1 with habit, pre-computed aggregate)
--   users -> user_stats (1:1, pre-computed aggregate)
--   event_log            (audit trail of every Kafka habit event)
--   habit_completions_archive (cold storage for old completions)
-- =====================================================================

CREATE TABLE users (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    email       VARCHAR(255) NOT NULL,
    timezone    VARCHAR(64)  NOT NULL DEFAULT 'UTC',
    created_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_username (username),
    UNIQUE KEY uk_users_email (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE habits (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    user_id      BIGINT        NOT NULL,
    name         VARCHAR(100)  NOT NULL,
    description  VARCHAR(500)  NULL,
    status       VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE | ARCHIVED
    created_at   TIMESTAMP(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at   TIMESTAMP(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    archived_at  TIMESTAMP(3)  NULL,
    PRIMARY KEY (id),
    -- "list my active habits" and per-user habit counts
    KEY idx_habits_user_status (user_id, status),
    CONSTRAINT fk_habits_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE habit_completions (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    habit_id         BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,   -- denormalised for per-user stats queries
    completion_date  DATE         NOT NULL,   -- the user's local calendar date
    completed_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    note             VARCHAR(255) NULL,
    PRIMARY KEY (id),
    -- one completion per habit per day; also serves history scans per habit
    UNIQUE KEY uk_completion_habit_date (habit_id, completion_date),
    -- per-user stats (counts in last 7/30 days) are range scans on this index
    KEY idx_completion_user_date (user_id, completion_date),
    -- archival job scans by date
    KEY idx_completion_date (completion_date),
    CONSTRAINT fk_completion_habit FOREIGN KEY (habit_id) REFERENCES habits (id),
    CONSTRAINT fk_completion_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE streaks (
    habit_id             BIGINT       NOT NULL,
    user_id              BIGINT       NOT NULL,
    current_streak       INT          NOT NULL DEFAULT 0,  -- length of run ending at last_completed_date
    longest_streak       INT          NOT NULL DEFAULT 0,
    streak_start_date    DATE         NULL,
    last_completed_date  DATE         NULL,
    version              BIGINT       NOT NULL DEFAULT 0,  -- optimistic locking
    updated_at           TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (habit_id),
    KEY idx_streaks_user (user_id),
    CONSTRAINT fk_streak_habit FOREIGN KEY (habit_id) REFERENCES habits (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE user_stats (
    user_id               BIGINT        NOT NULL,
    total_habits          INT           NOT NULL DEFAULT 0,
    active_habits         INT           NOT NULL DEFAULT 0,
    total_completions     BIGINT        NOT NULL DEFAULT 0,
    completions_last_7d   INT           NOT NULL DEFAULT 0,
    completions_last_30d  INT           NOT NULL DEFAULT 0,
    completion_rate_30d   DECIMAL(5, 2) NOT NULL DEFAULT 0,  -- percentage 0..100
    best_streak           INT           NOT NULL DEFAULT 0,
    active_streaks        INT           NOT NULL DEFAULT 0,  -- habits whose streak is still alive
    updated_at            TIMESTAMP(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id),
    CONSTRAINT fk_stats_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE event_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    event_id     CHAR(36)     NOT NULL,   -- UUID from the producer; makes consumption idempotent
    event_type   VARCHAR(32)  NOT NULL,
    user_id      BIGINT       NOT NULL,
    habit_id     BIGINT       NULL,
    payload      JSON         NOT NULL,
    occurred_at  TIMESTAMP(3) NOT NULL,
    logged_at    TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_log_event_id (event_id),
    KEY idx_event_log_user_time (user_id, occurred_at),
    KEY idx_event_log_occurred (occurred_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE habit_completions_archive (
    id               BIGINT       NOT NULL,   -- same id as the original row
    habit_id         BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,
    completion_date  DATE         NOT NULL,
    completed_at     TIMESTAMP(3) NOT NULL,
    note             VARCHAR(255) NULL,
    archived_at      TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_archive_habit_date (habit_id, completion_date),
    KEY idx_archive_user_date (user_id, completion_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
