package com.seecha.web;

import com.seecha.match.MatchQueue;
import com.seecha.match.MatchQueue.RoomVersion;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.websocket.CloseReason;
import jakarta.websocket.DeploymentException;
import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerContainer;
import jakarta.websocket.server.ServerEndpointConfig;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@WebServlet("/api/room/socket")
public final class RoomUpdates extends HttpServlet {
    private static final Map<Session, Subscription> SUBSCRIPTIONS = new ConcurrentHashMap<>();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!"websocket".equalsIgnoreCase(request.getHeader("Upgrade"))) {
            response.sendError(400);
            return;
        }
        String origin = System.getenv("SEECHA_PUBLIC_ORIGIN");
        if (origin == null || origin.isBlank()) {
            URI url = URI.create(request.getRequestURL().toString());
            origin = url.getScheme() + "://" + url.getRawAuthority();
        }
        if (!origin.equalsIgnoreCase(request.getHeader("Origin"))) {
            response.sendError(403);
            return;
        }

        HttpSession login = request.getSession(false);
        if (login == null || !(login.getAttribute("memberId") instanceof Long memberId)) {
            response.sendError(401);
            return;
        }
        RoomVersion version = MatchQueue.INSTANCE.roomVersion(memberId, System.currentTimeMillis());
        if (version == null) {
            response.sendError(404);
            return;
        }

        var container = (ServerContainer) getServletContext().getAttribute(ServerContainer.class.getName());
        if (container == null) {
            response.sendError(503);
            return;
        }
        var config = ServerEndpointConfig.Builder.create(UpdatesEndpoint.class, "/api/room/socket").build();
        config.getUserProperties().put("subscription", new Subscription(login, memberId, version));
        try {
            container.upgradeHttpToWebSocket(request, response, config, Map.of());
        } catch (DeploymentException exception) {
            throw new ServletException("Could not upgrade room updates connection", exception);
        }
    }

    public static final class UpdatesEndpoint extends Endpoint {
        @Override
        public void onOpen(Session socket, EndpointConfig config) {
            var subscription = (Subscription) config.getUserProperties().get("subscription");
            socket.setMaxTextMessageBufferSize(128);
            socket.setMaxBinaryMessageBufferSize(128);
            socket.getAsyncRemote().setSendTimeout(2000);
            socket.addMessageHandler(String.class, message -> {
                long now = System.currentTimeMillis();
                if ("ping".equals(message) && now - subscription.lastHeartbeat >= 10_000) {
                    subscription.lastHeartbeat = now;
                    notifyClient(socket, "pong");
                }
            });
            synchronized (SUBSCRIPTIONS) {
                long open = SUBSCRIPTIONS.values().stream()
                        .filter(item -> item.memberId == subscription.memberId).count();
                if (open < 8) {
                    SUBSCRIPTIONS.put(socket, subscription);
                    return;
                }
            }
            disconnect(socket);
        }

        @Override
        public void onClose(Session socket, CloseReason reason) {
            SUBSCRIPTIONS.remove(socket);
        }

        @Override
        public void onError(Session socket, Throwable error) {
            disconnect(socket);
        }
    }

    public static void publish() {
        long now = System.currentTimeMillis();
        SUBSCRIPTIONS.forEach((socket, subscription) -> {
            try {
                if (!subscription.authenticated() || now - subscription.lastHeartbeat > 90_000) {
                    disconnect(socket);
                    return;
                }
                RoomVersion current = MatchQueue.INSTANCE.roomVersion(subscription.memberId, now);
                if (current == null || current.key() != subscription.version.key()) {
                    disconnect(socket);
                    return;
                }
                if (!current.equals(subscription.version)) {
                    subscription.version = current;
                    notifyClient(socket, "changed");
                }
            } catch (RuntimeException exception) {
                disconnect(socket);
            }
        });
    }

    private static void notifyClient(Session socket, String message) {
        socket.getAsyncRemote().sendText(message, result -> {
            if (!result.isOK()) disconnect(socket);
        });
    }

    public static void closeAll() {
        SUBSCRIPTIONS.keySet().forEach(RoomUpdates::disconnect);
    }

    private static void disconnect(Session socket) {
        SUBSCRIPTIONS.remove(socket);
        try {
            socket.close();
        } catch (IOException | IllegalStateException ignored) {
            // 이미 닫힌 연결은 목록에서 제거하는 것으로 충분하다.
        }
    }

    private static final class Subscription {
        private final HttpSession login;
        private final long memberId;
        private RoomVersion version;
        private volatile long lastHeartbeat = System.currentTimeMillis();

        private Subscription(HttpSession login, long memberId, RoomVersion version) {
            this.login = login;
            this.memberId = memberId;
            this.version = version;
        }

        private boolean authenticated() {
            return Long.valueOf(memberId).equals(login.getAttribute("memberId"));
        }
    }
}
