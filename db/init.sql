CREATE DATABASE IF NOT EXISTS seecha
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE seecha;

CREATE TABLE IF NOT EXISTS members (
    member_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(24) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL UNIQUE,
    password_hash VARCHAR(60) CHARACTER SET ascii NOT NULL,
    nickname VARCHAR(16),
    CONSTRAINT uq_members_nickname UNIQUE (nickname),
    adult_confirmed BOOLEAN NOT NULL,
    is_admin BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS member_profiles (
    member_id BIGINT UNSIGNED PRIMARY KEY,
    age_group VARCHAR(16) NOT NULL,
    region VARCHAR(16),
    childhood_region VARCHAR(16),
    life_stage VARCHAR(24) NOT NULL,
    mbti VARCHAR(8),
    field VARCHAR(24),
    CONSTRAINT fk_profile_member FOREIGN KEY (member_id) REFERENCES members(member_id) ON DELETE CASCADE
);

-- Keep legacy residence values separate. Existing members can choose a growth region when editing.
SET @seecha_profile_migration = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'member_profiles'
              AND column_name = 'childhood_region'),
    'DO 0',
    'ALTER TABLE member_profiles MODIFY region VARCHAR(16) NULL, ADD childhood_region VARCHAR(16) NULL'
);
PREPARE seecha_profile_statement FROM @seecha_profile_migration;
EXECUTE seecha_profile_statement;
DEALLOCATE PREPARE seecha_profile_statement;

SET @seecha_nickname_migration = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'members' AND column_name = 'nickname'),
    'DO 0', 'ALTER TABLE members ADD nickname VARCHAR(16) NULL'
);
PREPARE seecha_nickname_statement FROM @seecha_nickname_migration;
EXECUTE seecha_nickname_statement;
DEALLOCATE PREPARE seecha_nickname_statement;

SET @seecha_unique_nickname = IF(
    EXISTS (SELECT 1 FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'members' AND index_name = 'uq_members_nickname'),
    'DO 0', 'ALTER TABLE members ADD CONSTRAINT uq_members_nickname UNIQUE (nickname)'
);
PREPARE seecha_unique_nickname_statement FROM @seecha_unique_nickname;
EXECUTE seecha_unique_nickname_statement;
DEALLOCATE PREPARE seecha_unique_nickname_statement;

CREATE TABLE IF NOT EXISTS chat_topics (
    topic_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    category VARCHAR(32) NOT NULL,
    scenario VARCHAR(500) NOT NULL,
    question_one VARCHAR(300) NOT NULL,
    question_two VARCHAR(300) NOT NULL,
    question_three VARCHAR(300) NOT NULL,
    follow_up_scenario_one VARCHAR(180) NULL,
    follow_up_scenario_two VARCHAR(180) NULL,
    follow_up_scenario_three VARCHAR(180) NULL,
    story_title VARCHAR(100) NULL,
    opening_title VARCHAR(60) NULL,
    follow_up_title_one VARCHAR(60) NULL,
    follow_up_title_two VARCHAR(60) NULL,
    follow_up_title_three VARCHAR(60) NULL,
    stage_title_one VARCHAR(60) NULL,
    stage_title_two VARCHAR(60) NULL,
    stage_title_three VARCHAR(60) NULL,
    stage_title_four VARCHAR(60) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_chat_topic_scenario (scenario),
    KEY ix_chat_topic_category (category)
);

CREATE TABLE IF NOT EXISTS manual_chat_topics LIKE chat_topics;

SET @seecha_admin_migration = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'members' AND column_name = 'is_admin'),
    'DO 0', 'ALTER TABLE members ADD is_admin BOOLEAN NOT NULL DEFAULT FALSE'
);
PREPARE seecha_admin_statement FROM @seecha_admin_migration;
EXECUTE seecha_admin_statement;
DEALLOCATE PREPARE seecha_admin_statement;
CREATE TABLE IF NOT EXISTS perspective_notes (
    member_id BIGINT UNSIGNED NOT NULL,
    conversation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    story_step TINYINT UNSIGNED NOT NULL,
    note VARCHAR(1500) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (member_id, conversation_id, story_step),
    CONSTRAINT fk_perspective_member FOREIGN KEY (member_id) REFERENCES members(member_id) ON DELETE CASCADE,
    CONSTRAINT chk_perspective_step CHECK (story_step BETWEEN 1 AND 4)
);
CREATE TABLE IF NOT EXISTS disabled_chat_topics (
    source ENUM('generated', 'manual') NOT NULL,
    topic_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (source, topic_id)
);

CREATE TABLE IF NOT EXISTS chat_reports (
    report_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    reporter_id BIGINT UNSIGNED NOT NULL,
    conversation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    message_sequence BIGINT UNSIGNED NOT NULL,
    sender_nickname VARCHAR(16) NOT NULL,
    message_text VARCHAR(500) NOT NULL,
    reason ENUM('abuse', 'privacy', 'other') NOT NULL,
    status ENUM('open', 'reviewed', 'dismissed') NOT NULL DEFAULT 'open',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_chat_report (reporter_id, conversation_id, message_sequence),
    CONSTRAINT fk_reporter FOREIGN KEY (reporter_id) REFERENCES members(member_id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS chat_suspensions (
    member_id BIGINT UNSIGNED PRIMARY KEY,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (member_id) REFERENCES members(member_id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS chat_blocks (
    member_id BIGINT UNSIGNED NOT NULL,
    blocked_id BIGINT UNSIGNED NOT NULL,
    PRIMARY KEY (member_id, blocked_id),
    INDEX (blocked_id),
    FOREIGN KEY (member_id) REFERENCES members(member_id) ON DELETE CASCADE,
    FOREIGN KEY (blocked_id) REFERENCES members(member_id) ON DELETE CASCADE
);
