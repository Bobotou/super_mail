package com.supermail.ai.settings;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AiSettingsRepository {
    private static final RowMapper<AiSettings> ROW_MAPPER = (resultSet, rowNum) -> new AiSettings(
            resultSet.getObject("id", UUID.class),
            resultSet.getObject("user_id", UUID.class),
            resultSet.getString("base_url"),
            resultSet.getString("model"),
            resultSet.getString("encrypted_api_key"),
            resultSet.getInt("request_timeout_seconds"),
            resultSet.getBoolean("enabled"),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbc;

    public AiSettingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AiSettings> findByUserId(UUID userId) {
        return jdbc.query("""
                SELECT id, user_id, base_url, model, encrypted_api_key, request_timeout_seconds, enabled, created_at, updated_at
                FROM ai_settings WHERE user_id = ?
                """, ROW_MAPPER, userId).stream().findFirst();
    }

    public AiSettings upsert(AiSettings settings) {
        return jdbc.queryForObject("""
                INSERT INTO ai_settings (id, user_id, base_url, model, encrypted_api_key, request_timeout_seconds, enabled)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET
                    base_url = EXCLUDED.base_url,
                    model = EXCLUDED.model,
                    encrypted_api_key = EXCLUDED.encrypted_api_key,
                    request_timeout_seconds = EXCLUDED.request_timeout_seconds,
                    enabled = EXCLUDED.enabled,
                    updated_at = CURRENT_TIMESTAMP
                RETURNING id, user_id, base_url, model, encrypted_api_key, request_timeout_seconds, enabled, created_at, updated_at
                """, ROW_MAPPER, settings.id(), settings.userId(), settings.baseUrl(), settings.model(),
                settings.encryptedApiKey(), settings.requestTimeoutSeconds(), settings.enabled());
    }
}
