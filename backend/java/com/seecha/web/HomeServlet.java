package com.seecha.web;

import com.seecha.dao.MemberDao;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("")
public class HomeServlet extends HttpServlet {
    private final MemberDao members = new MemberDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setAttribute("serviceName", "시차");
        var session = request.getSession(false);
        if (session != null && session.getAttribute("memberId") instanceof Long memberId) {
            Object nickname = session.getAttribute("accountNickname");
            if (nickname == null) {
                try {
                    nickname = members.nickname(memberId);
                    session.setAttribute("accountNickname", nickname);
                } catch (SQLException exception) {
                    log("Could not load profile nickname (SQL state " + exception.getSQLState() + ")");
                }
            }
            request.setAttribute("homeNickname", nickname);
            try {
                request.setAttribute("canManage", members.isAdmin(memberId));
            } catch (SQLException exception) {
                log("Could not load admin menu (SQL state " + exception.getSQLState() + ")");
            }
        }
        request.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(request, response);
    }
}
