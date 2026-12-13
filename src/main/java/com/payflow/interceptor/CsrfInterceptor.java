package com.payflow.interceptor;

import com.payflow.exception.InvalidCsrfTokenException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.WebUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;

/**
 * Cross-Site Request Forgery (CSRF) protection.
 *
 * Every GET gives the session a random token, and every form puts it in a
 * hidden "_csrf" field (common/csrf.jspf). A POST is only processed when it
 * sends back the token of ITS OWN session. Another website can make your
 * browser send a POST to PayFlow, but it cannot read the token, so that POST
 * is rejected.
 */
public class CsrfInterceptor implements HandlerInterceptor {

    public static final String PARAMETER = "_csrf";
    private static final String SESSION_ATTRIBUTE = "payflowCsrfToken";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Pages whose form can simply be shown again after a rejected POST. */
    private static final Set<String> FORM_PAGES = Set.of("/login", "/register", "/transfer");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        switch (request.getMethod()) {
            case "GET", "HEAD" -> {
                tokenFor(request.getSession());
                response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                return true;
            }
            case "OPTIONS", "TRACE" -> {
                return true;
            }
            default -> {
                HttpSession session = request.getSession(false);
                String submitted = request.getParameter(PARAMETER);
                if (session != null && submitted != null && matches(tokenFor(session), submitted)) {
                    return true;
                }
                // Typical cause: the page was opened before the session ended
                // (logout, timeout, server restart). Nothing is processed.
                throw new InvalidCsrfTokenException(freshFormPath(request));
            }
        }
    }

    /** Gives the session a new token, e.g. at login, so a token seen before login is useless afterwards. */
    public static void rotateToken(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
        tokenFor(session);
    }

    private static String freshFormPath(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (FORM_PAGES.contains(path)) {
            return path;
        }
        // Every other POST (logout, admin flag) is behind the login check.
        return path.startsWith("/admin/") ? "/admin/transactions" : "/dashboard";
    }

    public static String tokenFor(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            String token = (String) session.getAttribute(SESSION_ATTRIBUTE);
            if (token == null) {
                byte[] randomBytes = new byte[32];
                RANDOM.nextBytes(randomBytes);
                token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
                session.setAttribute(SESSION_ATTRIBUTE, token);
            }
            return token;
        }
    }

    private static boolean matches(String token, String submitted) {
        return submitted.length() == token.length()
                && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), submitted.getBytes(StandardCharsets.UTF_8));
    }
}
