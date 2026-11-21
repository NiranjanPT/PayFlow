package com.payflow.interceptor;

import com.payflow.dto.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * The guard at the door. Runs before every controller method (except the
 * paths excluded in WebConfig) and sends visitors without a login to /login.
 */
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        // false = do not create a new session just to check for one
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(SessionUser.SESSION_KEY) != null) {
            // Pages with account data must not be stored by the browser: otherwise,
            // after logout, the Back button would show the balance from the cache.
            response.setHeader("Cache-Control", "no-store");
            return true; // logged in: continue to the controller
        }
        response.sendRedirect(request.getContextPath() + "/login");
        return false; // stop here: the controller is never called
    }
}
