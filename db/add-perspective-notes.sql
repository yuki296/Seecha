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
