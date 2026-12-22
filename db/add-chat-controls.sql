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
