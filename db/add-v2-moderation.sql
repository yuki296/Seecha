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
