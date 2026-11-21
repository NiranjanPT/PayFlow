package com.payflow.dao;

import com.payflow.entity.User;

import java.util.Optional;

/**
 * Data access for users. Services depend on this interface, not on the
 * implementation, so tests can swap in a mock and the storage could change
 * without touching the services.
 */
public interface UserDao {

    void save(User user);

    Optional<User> findById(Long id);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);
}
