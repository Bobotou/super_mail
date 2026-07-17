package com.supermail.auth;

import java.sql.Timestamp;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AuthRepository {
    private static final RowMapper<User> USER_ROW_MAPPER = (resultSet, rowNum) -> new User(
            resultSet.getObject("id", java.util.UUID.class),
            resultSet.getString("email"),
            resultSet.getString("password_hash"),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbcTemplate;

    public AuthRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public User insert(User user) {
        jdbcTemplate.update(
                "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
                user.id(), user.email(), user.passwordHash());
        return findByEmail(user.email()).orElseThrow();
    }

    public Optional<User> findByEmail(String email) {
        return jdbcTemplate.query(
                "SELECT id, email, password_hash, created_at, updated_at FROM users WHERE email = ?",
                USER_ROW_MAPPER,
                email.trim().toLowerCase(java.util.Locale.ROOT)).stream().findFirst();
    }
}
