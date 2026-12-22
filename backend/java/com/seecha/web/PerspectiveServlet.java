package com.seecha.web;

import com.seecha.dao.PerspectiveDao;
import com.seecha.match.MatchQueue;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

@WebServlet("/perspectives")
public final class PerspectiveServlet extends HttpServlet {
    private final PerspectiveDao notes = new PerspectiveDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        handle(request, response, false);
    }

    @Override
    protected void doHead(HttpServletRequest request, HttpServletResponse response) {
        var login = request.getSession(false);
        long memberId = (Long) login.getAttribute("memberId");
        var room = MatchQueue.INSTANCE.room(memberId, System.currentTimeMillis());
        boolean active = room != null && !room.ended()
                && room.conversationId().toString().equals(request.getParameter("conversation"));
        response.setStatus(active ? 204 : 404);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        handle(request, response, true);
    }

    private void handle(HttpServletRequest request, HttpServletResponse response, boolean write)
            throws IOException, ServletException {
        var login = request.getSession(false);
        if (login == null || !(login.getAttribute("memberId") instanceof Long memberId)) {
            response.sendError(401);
            return;
        }
        if (!write && request.getParameter("conversation") == null) {
            try {
                request.setAttribute("history", notes.history(memberId));
                request.setAttribute("historyView", true);
                request.getRequestDispatcher("/WEB-INF/views/perspectives.jsp").forward(request, response);
            } catch (SQLException exception) {
                log("Perspective history error (SQL state " + exception.getSQLState() + ")");
                response.sendError(503);
            }
            return;
        }
        UUID conversation;
        try {
            conversation = UUID.fromString(request.getParameter("conversation"));
        } catch (IllegalArgumentException | NullPointerException exception) {
            response.sendError(400);
            return;
        }
        var room = MatchQueue.INSTANCE.room(memberId, System.currentTimeMillis());
        boolean current = room != null && conversation.equals(room.conversationId());
        int currentStep = current && !room.ended() ? room.step() : 0;
        try {
            Map<Integer, String> own = notes.list(memberId, conversation);
            if (!current && own.isEmpty()) {
                response.sendError(404);
                return;
            }
            if (write) {
                Object token = login.getAttribute("accountFormToken");
                if (token == null || !token.equals(request.getParameter("token"))) {
                    response.sendError(403);
                    return;
                }
                String rawStep = request.getParameter("step");
                if (rawStep == null || !rawStep.matches("[1-4]")) {
                    response.sendError(400);
                    return;
                }
                int step = Integer.parseInt(rawStep);
                boolean showedStep = currentStep != 0 && (step == 1
                        || room.questions().stream().anyMatch(question -> question.number() + 1 == step));
                if (!showedStep && !own.containsKey(step)) {
                    response.sendError(403);
                    return;
                }
                switch (String.valueOf(request.getParameter("action"))) {
                    case "delete" -> notes.delete(memberId, conversation, step);
                    case "save" -> {
                        String note = request.getParameter("note");
                        if (note == null || note.isBlank() || note.length() > 1500) {
                            response.sendError(400);
                            return;
                        }
                        notes.save(memberId, conversation, step, note.strip());
                    }
                    default -> {
                        response.sendError(400);
                        return;
                    }
                }
                AccountServlet.redirect(request, response, "/perspectives?conversation=" + conversation);
                return;
            }
            var displayNotes = new java.util.HashMap<String, String>();
            own.forEach((step, note) -> displayNotes.put(step.toString(), note));
            request.setAttribute("ownNotes", displayNotes);
            request.setAttribute("currentStep", currentStep);
            request.setAttribute("returnToRoom", current);
            request.setAttribute("conversation", conversation.toString());
            request.getRequestDispatcher("/WEB-INF/views/perspectives.jsp").forward(request, response);
        } catch (SQLException exception) {
            log("Perspective database error (SQL state " + exception.getSQLState() + ")");
            response.sendError(503, "관점 기록을 불러올 수 없어요.");
        }
    }
}
