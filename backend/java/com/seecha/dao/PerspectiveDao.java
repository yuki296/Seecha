package com.seecha.dao;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class PerspectiveDao {
    private final MemberDao database = new MemberDao();

    public java.util.List<Map<String, String>> history(long memberId) throws SQLException {
        var history = new java.util.ArrayList<Map<String, String>>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 SELECT conversation_id, MAX(updated_at) FROM perspective_notes
                 WHERE member_id = ? GROUP BY conversation_id ORDER BY MAX(updated_at) DESC LIMIT 50
                 """)) {
            statement.setLong(1, memberId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) history.add(Map.of("conversation", rows.getString(1),
                        "date", rows.getTimestamp(2).toLocalDateTime().toLocalDate().toString()));
            }
        }
        return history;
    }

    public Map<Integer, String> list(long memberId, UUID conversation) throws SQLException {
        var notes = new LinkedHashMap<Integer, String>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 SELECT story_step, note FROM perspective_notes
                 WHERE member_id = ? AND conversation_id = ? ORDER BY story_step
                 """)) {
            statement.setLong(1, memberId);
            statement.setString(2, conversation.toString());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) notes.put(rows.getInt(1), rows.getString(2));
            }
        }
        return notes;
    }

    public void save(long memberId, UUID conversation, int step, String note) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 INSERT INTO perspective_notes (member_id, conversation_id, story_step, note)
                 VALUES (?, ?, ?, ?) AS incoming ON DUPLICATE KEY UPDATE note = incoming.note
                 """)) {
            statement.setLong(1, memberId);
            statement.setString(2, conversation.toString());
            statement.setInt(3, step);
            statement.setString(4, note);
            statement.executeUpdate();
        }
    }

    public void delete(long memberId, UUID conversation, int step) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 DELETE FROM perspective_notes WHERE member_id = ? AND conversation_id = ? AND story_step = ?
                 """)) {
            statement.setLong(1, memberId);
            statement.setString(2, conversation.toString());
            statement.setInt(3, step);
            statement.executeUpdate();
        }
    }
}
