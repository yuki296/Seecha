package com.seecha.dao;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

public final class ChatControlDao {
    private final MemberDao database = new MemberDao();

    public boolean suspended(long memberId) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement(
                     "SELECT active FROM chat_suspensions WHERE member_id = ?")) {
            statement.setLong(1, memberId);
            try (var rows = statement.executeQuery()) {
                return rows.next() && rows.getBoolean(1);
            }
        }
    }

    public void setSuspended(long memberId, boolean suspended) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 INSERT INTO chat_suspensions (member_id, active)
                 SELECT member_id, ? FROM members WHERE member_id = ? AND is_admin = FALSE
                 ON DUPLICATE KEY UPDATE active = ?
                 """)) {
            statement.setBoolean(1, suspended);
            statement.setLong(2, memberId);
            statement.setBoolean(3, suspended);
            statement.executeUpdate();
        }
    }

    public Set<Long> excludedPartners(long memberId) throws SQLException {
        var excluded = new HashSet<Long>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 SELECT blocked_id FROM chat_blocks WHERE member_id = ?
                 UNION SELECT member_id FROM chat_blocks WHERE blocked_id = ?
                 """)) {
            statement.setLong(1, memberId);
            statement.setLong(2, memberId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) excluded.add(rows.getLong(1));
            }
        }
        return excluded;
    }

    public void block(long memberId, long blockedId) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 INSERT INTO chat_blocks (member_id, blocked_id)
                 VALUES (?, ?) ON DUPLICATE KEY UPDATE blocked_id = ?
                 """)) {
            statement.setLong(1, memberId);
            statement.setLong(2, blockedId);
            statement.setLong(3, blockedId);
            statement.executeUpdate();
        }
    }
}
