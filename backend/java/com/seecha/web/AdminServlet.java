package com.seecha.web;

import com.seecha.chat.ChatLifecycle;
import com.seecha.dao.MemberDao;
import com.seecha.dao.ReportDao;
import com.seecha.dao.TopicDao;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Set;

@WebServlet("/admin")
public final class AdminServlet extends HttpServlet {
    private final MemberDao members = new MemberDao();
    private final TopicDao topics = new TopicDao();
    private final com.seecha.dao.ChatControlDao chatControls = new com.seecha.dao.ChatControlDao();
    private final ReportDao reports = new ReportDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        handle(request, response, false);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean write)
            throws IOException, ServletException {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("memberId") instanceof Long id)) {
            response.sendError(401);
            return;
        }
        try {
            if (!members.isAdmin(id)) {
                response.sendError(403);
                return;
            }
            if (!write) {
                request.setAttribute("topics", topics.manage(filter(request, "category"),
                        filter(request, "keyword"), filter(request, "source")));
                request.setAttribute("members", members.recentMembers(filter(request, "member")));
                request.setAttribute("reports", reports.recent());
                request.getRequestDispatcher("/WEB-INF/views/admin.jsp").forward(request, response);
                return;
            }
            Object token = session.getAttribute("accountFormToken");
            if (token == null || !token.equals(request.getParameter("token"))) {
                response.sendError(403);
                return;
            }
            long item = Long.parseLong(request.getParameter("id"));
            String action = String.valueOf(request.getParameter("action"));
            String value = String.valueOf(request.getParameter("value"));
            if (item <= 0) throw new IllegalArgumentException();
            switch (action) {
                case "enable", "disable" -> {
                    topics.setEnabled(value, item, action.equals("enable"));
                    ChatLifecycle.applyStoredTopics();
                }
                case "suspend-chat", "restore-chat" -> {
                    boolean suspended = action.equals("suspend-chat");
                    var queue = com.seecha.match.MatchQueue.INSTANCE;
                    synchronized (queue) {
                        if (!members.isAdmin(item)) {
                            chatControls.setSuspended(item, suspended);
                            if (suspended) queue.cancel(item, System.currentTimeMillis());
                        }
                    }
                }
                case "report" -> {
                    if (!Set.of("open", "reviewed", "dismissed").contains(value)) throw new IllegalArgumentException();
                    reports.update(item, value);
                }
                default -> throw new IllegalArgumentException();
            }
            AccountServlet.redirect(request, response, "/admin");
        } catch (IllegalArgumentException exception) {
            response.sendError(400);
        } catch (SQLException exception) {
            log("Admin database error (SQL state " + exception.getSQLState() + ")");
            response.sendError(503);
        }
    }

    private static String filter(HttpServletRequest request, String key) {
        String value = request.getParameter(key);
        return value == null ? "" : value.strip().substring(0, Math.min(value.strip().length(), 100));
    }
}
