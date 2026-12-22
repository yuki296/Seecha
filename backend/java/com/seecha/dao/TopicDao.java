package com.seecha.dao;

import com.seecha.chat.TopicStory;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TopicDao {
    private final MemberDao database = new MemberDao();

    public List<TopicStory> recent() throws SQLException {
        String sql = """
                SELECT scenario, question_one, question_two, question_three, follow_up_scenario_one, follow_up_scenario_two, follow_up_scenario_three,
                       category, story_title, COALESCE(stage_title_one, opening_title),
                       COALESCE(stage_title_two, follow_up_title_one), COALESCE(stage_title_three, follow_up_title_two),
                       COALESCE(stage_title_four, follow_up_title_three)
                FROM chat_topics AS t WHERE NOT EXISTS (SELECT 1 FROM disabled_chat_topics d
                    WHERE d.source = 'generated' AND d.topic_id = t.topic_id)
                ORDER BY topic_id DESC LIMIT 30
                """;
        return load(sql);
    }

    public List<TopicStory> manualTopics() throws SQLException {
        return load("""
                SELECT scenario, question_one, question_two, question_three, follow_up_scenario_one, follow_up_scenario_two, follow_up_scenario_three, category, story_title, COALESCE(stage_title_one, opening_title),
                       COALESCE(stage_title_two, follow_up_title_one), COALESCE(stage_title_three, follow_up_title_two),
                       COALESCE(stage_title_four, follow_up_title_three)
                FROM manual_chat_topics AS t WHERE NOT EXISTS (SELECT 1 FROM disabled_chat_topics d
                    WHERE d.source = 'manual' AND d.topic_id = t.topic_id)
                """);
    }

    private List<TopicStory> load(String sql) throws SQLException {
        try (var connection = database.connect(); var statement = connection.prepareStatement(sql);
                var rows = statement.executeQuery()) {
            List<TopicStory> topics = new ArrayList<>();
            while (rows.next()) {
                var stages = new ArrayList<TopicStory.Stage>(3);
                for (int index = 0; index < 3; index++) {
                    stages.add(new TopicStory.Stage(java.util.Objects.toString(rows.getString(index + 5), ""),
                            rows.getString(index + 2), java.util.Objects.toString(rows.getString(index + 11), "")));
                }
                topics.add(new TopicStory(rows.getString(1), rows.getString(8),
                        java.util.Objects.toString(rows.getString(9), ""),
                        java.util.Objects.toString(rows.getString(10), ""), stages));
            }
            return List.copyOf(topics);
        }
    }

    public List<Map<String, String>> search(String keyword, String category) throws SQLException {
        String sql = """
                SELECT category, scenario FROM chat_topics
                WHERE (? = '' OR category = ?) AND (? = '' OR LOCATE(?, scenario) > 0)
                ORDER BY topic_id DESC LIMIT 50
                """;
        try (var connection = database.connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, category);
            statement.setString(2, category);
            statement.setString(3, keyword);
            statement.setString(4, keyword);
            try (var rows = statement.executeQuery()) {
                List<Map<String, String>> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(Map.of("category", rows.getString(1), "scenario", rows.getString(2)));
                }
                return List.copyOf(results);
            }
        }
    }

    public List<Map<String, Object>> manage(String category, String keyword, String source) throws SQLException {
        String fields = """
                topic_id, category, scenario, question_one, question_two, question_three,
                follow_up_scenario_one, follow_up_scenario_two, follow_up_scenario_three,
                COALESCE(stage_title_one, opening_title, '') AS opening,
                COALESCE(stage_title_two, follow_up_title_one, '') AS step_two,
                COALESCE(stage_title_three, follow_up_title_two, '') AS step_three,
                COALESCE(stage_title_four, follow_up_title_three, '') AS step_four
                """;
        String sql = """
                SELECT t.*, d.topic_id IS NOT NULL AS disabled
                FROM (SELECT 'generated' AS source, %s FROM chat_topics
                      UNION ALL SELECT 'manual', %s FROM manual_chat_topics) t
                LEFT JOIN disabled_chat_topics d ON d.source = t.source AND d.topic_id = t.topic_id
                WHERE (? = '' OR t.source = ?) AND (? = '' OR t.category = ?) AND (? = '' OR LOCATE(?, CONCAT_WS(' ',
                    t.scenario, t.question_one, t.question_two, t.question_three,
                    t.follow_up_scenario_one, t.follow_up_scenario_two, t.follow_up_scenario_three,
                    t.opening, t.step_two, t.step_three, t.step_four)) > 0)
                ORDER BY t.source, t.topic_id DESC LIMIT 100
                """.formatted(fields, fields);
        var results = new ArrayList<Map<String, Object>>();
        try (var connection = database.connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, source);
            statement.setString(2, source);
            statement.setString(3, category);
            statement.setString(4, category);
            statement.setString(5, keyword);
            statement.setString(6, keyword);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    var steps = new ArrayList<Map<String, Object>>(3);
                    for (int index = 0; index < 3; index++) {
                        steps.add(Map.of("number", index + 2, "title", rows.getString(12 + index),
                                "scenario", java.util.Objects.toString(rows.getString(8 + index), ""),
                                "question", java.util.Objects.toString(rows.getString(5 + index), "")));
                    }
                    results.add(Map.of("id", rows.getLong("topic_id"), "source", rows.getString("source"),
                            "category", rows.getString("category"), "scenario", rows.getString("scenario"),
                            "opening", rows.getString("opening"), "steps", steps, "disabled", rows.getBoolean("disabled")));
                }
            }
        }
        return results;
    }

    public void setEnabled(String source, long id, boolean enabled) throws SQLException {
        String table = switch (source) {
            case "manual" -> "manual_chat_topics";
            case "generated" -> "chat_topics";
            default -> throw new IllegalArgumentException("Unknown topic source");
        };
        String sql = enabled ? "DELETE FROM disabled_chat_topics WHERE source = ? AND topic_id = ?"
                : "INSERT INTO disabled_chat_topics (source, topic_id) SELECT ?, topic_id FROM " + table
                  + " WHERE topic_id = ? ON DUPLICATE KEY UPDATE topic_id = disabled_chat_topics.topic_id";
        try (var connection = database.connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, source);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    // 생성된 첫 단계와 세 보조 단계의 제목·상황·질문을 함께 저장한다.
    public void save(String category, TopicStory topic) throws SQLException {
        String sql = """
                INSERT INTO chat_topics (category, scenario, question_one, question_two, question_three,
                                         follow_up_scenario_one, follow_up_scenario_two, follow_up_scenario_three,
                                         story_title, stage_title_one, stage_title_two, stage_title_three, stage_title_four)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULLIF(?, ''), NULLIF(?, ''), NULLIF(?, ''), NULLIF(?, ''), NULLIF(?, ''))
                ON DUPLICATE KEY UPDATE topic_id = topic_id
                """;
        try (var connection = database.connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, category);
            statement.setString(2, topic.opening());
            statement.setString(9, topic.title());
            statement.setString(10, topic.openingTitle());
            for (int index = 0; index < topic.stages().size(); index++) {
                var stage = topic.stages().get(index);
                statement.setString(index + 3, stage.question());
                statement.setString(index + 6, stage.scenario());
                statement.setString(index + 11, stage.title());
            }
            statement.executeUpdate();
        }
    }
}
