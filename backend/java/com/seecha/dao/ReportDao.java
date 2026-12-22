package com.seecha.dao;

import com.seecha.match.MatchQueue.Message;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ReportDao {
    private final MemberDao database = new MemberDao();

    public void save(long memberId, UUID conversation, Message message, String reason) throws SQLException {
        try (var connection = database.connect(); var statement = connection.prepareStatement("""
                INSERT INTO chat_reports (reporter_id, conversation_id, message_sequence, sender_nickname, message_text, reason)
                VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE report_id = report_id
                """)) {
            statement.setLong(1, memberId);
            statement.setString(2, conversation.toString());
            statement.setLong(3, message.sequence());
            statement.setString(4, message.nickname());
            statement.setString(5, message.text());
            statement.setString(6, reason);
            statement.executeUpdate();
        }
    }

    public List<Map<String, Object>> recent() throws SQLException {
        var reports = new ArrayList<Map<String, Object>>();
        try (var connection = database.connect();
             var statement = connection.prepareStatement("""
                 SELECT report_id, sender_nickname, message_text, reason, status
                 FROM chat_reports ORDER BY (status = 'open') DESC, report_id DESC LIMIT 100
                 """);
             var rows = statement.executeQuery()) {
            while (rows.next()) reports.add(Map.of("id", rows.getLong(1), "nickname", rows.getString(2),
                    "message", rows.getString(3), "reason", rows.getString(4), "status", rows.getString(5)));
        }
        return reports;
    }

    public void update(long id, String status) throws SQLException {
        try (var connection = database.connect();
             var statement = connection.prepareStatement("UPDATE chat_reports SET status = ? WHERE report_id = ?")) {
            statement.setString(1, status);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }
}
