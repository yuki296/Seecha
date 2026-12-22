package com.seecha.chat;

import com.seecha.dao.TopicDao;
import com.seecha.match.MatchQueue;
import com.seecha.web.RoomUpdates;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@WebListener
public final class ChatLifecycle implements ServletContextListener {
    private final TopicDao topics = new TopicDao();
    private ScheduledExecutorService housekeeping;
    private ScheduledExecutorService topicWorker;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        String publicOrigin = System.getenv("SEECHA_PUBLIC_ORIGIN");
        if (publicOrigin != null && !publicOrigin.isBlank()) {
            event.getServletContext().getSessionCookieConfig().setSecure(true);
        }
        // 외부 API 응답을 기다리는 동안에도 대기실과 채팅방의 정리 작업은 계속 실행한다.
        housekeeping = Executors.newSingleThreadScheduledExecutor();
        housekeeping.scheduleWithFixedDelay(() -> MatchQueue.INSTANCE.tick(System.currentTimeMillis()),
                0, 5, TimeUnit.SECONDS);
        housekeeping.scheduleWithFixedDelay(RoomUpdates::publish, 0, 250, TimeUnit.MILLISECONDS);
        topicWorker = Executors.newSingleThreadScheduledExecutor();
        topicWorker.execute(() -> loadManualTopics(event));
        if (ChatProviders.generationEnabled()) {
            topicWorker.scheduleWithFixedDelay(() -> refreshTopics(event), 1, 30, TimeUnit.MINUTES);
        }
    }

    private void loadManualTopics(ServletContextEvent event) {
        try {
            applyStoredTopics();
        } catch (SQLException exception) {
            event.getServletContext().log("Could not load manual chat topics: " + exception.getClass().getSimpleName());
        }
    }

    private void refreshTopics(ServletContextEvent event) {
        try {
            var topic = ChatProviders.generate();
            boolean duplicate = topics.recent().stream()
                    .anyMatch(existing -> TopicRules.similarOpening(existing.opening(), topic.story().opening()));
            if (!duplicate) topics.save(topic.category(), topic.story());
            applyStoredTopics();
        } catch (IOException | SQLException | RuntimeException exception) {
            loadManualTopics(event);
            event.getServletContext().log("Could not refresh chat topics: " + exception.getClass().getSimpleName());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    public static synchronized void applyStoredTopics() throws SQLException {
        var dao = new TopicDao();
        List<TopicStory> generated = dao.recent().stream()
                .filter(topic -> TopicRules.eligible(topic.opening())).toList();
        if (generated.isEmpty()) {
            MatchQueue.INSTANCE.useManualTopics(dao.manualTopics());
        } else {
            MatchQueue.INSTANCE.useTopics(generated);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        housekeeping.shutdownNow();
        RoomUpdates.closeAll();
        topicWorker.shutdownNow();
    }
}
