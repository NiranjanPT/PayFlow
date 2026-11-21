package com.payflow.interceptor;

import com.payflow.dto.SessionUser;
import com.payflow.exception.AccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Second guard, only for /admin/**. AuthInterceptor has already run (it is
 * registered first), so we know someone is logged in; here we check the role.
 *
 * Throwing (instead of writing a response here) hands the problem to
 * GlobalExceptionHandler, which renders the same 403 page as everywhere else.
 */
public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        HttpSession session = request.getSession(false);
        SessionUser user = (session == null) ? null : (SessionUser) session.getAttribute(SessionUser.SESSION_KEY);
        if (user == null || !user.isAdmin()) {
            throw new AccessDeniedException("This page is only for administrators.");
        }
        return true;
    }
}
