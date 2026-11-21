package com.payflow.dto;

import com.payflow.entity.Role;
import com.payflow.entity.User;

import java.io.Serializable;

/**
 * The small, read-only "visitor badge" stored in the HttpSession after login.
 *
 * We do NOT store the User entity in the session: it carries the password
 * hash, it goes stale when the database changes, and its lazy relationships
 * would throw LazyInitializationException on a later request.
 * Serializable lets Tomcat save sessions to disk on restart.
 */
public class SessionUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /** The session attribute name. JSPs read it as ${sessionScope.loggedInUser}. */
    public static final String SESSION_KEY = "loggedInUser";

    private final Long id;
    private final String username;
    private final String fullName;
    private final Role role;

    public SessionUser(Long id, String username, String fullName, Role role) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
    }

    public static SessionUser from(User user) {
        return new SessionUser(user.getId(), user.getUsername(), user.getFullName(), user.getRole());
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
