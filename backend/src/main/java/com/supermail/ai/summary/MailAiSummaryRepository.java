package com.supermail.ai.summary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.postgresql.util.PGobject;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MailAiSummaryRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public MailAiSummaryRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public Optional<MailAiSummary> find(UUID userId, UUID messageId) {
        return jdbc.query("""
                SELECT * FROM mail_ai_summaries
                WHERE user_id = ? AND message_id = ?
                """, (rs, rowNum) -> map(rs), userId, messageId).stream().findFirst();
    }

    public MailAiSummary upsert(MailAiSummary summary) {
        return jdbc.query("""
                INSERT INTO mail_ai_summaries (id, user_id, message_id, summary_json, model, source_truncated, generated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, message_id) DO UPDATE SET
                    summary_json = EXCLUDED.summary_json,
                    model = EXCLUDED.model,
                    source_truncated = EXCLUDED.source_truncated,
                    generated_at = EXCLUDED.generated_at
                RETURNING *
                """, (rs, rowNum) -> map(rs), summary.id(), summary.userId(), summary.messageId(), json(summary.summary()),
                summary.model(), summary.sourceTruncated(), Timestamp.from(summary.generatedAt())).getFirst();
    }

    private MailAiSummary map(ResultSet rs) throws SQLException {
        Timestamp generatedAt = rs.getTimestamp("generated_at");
        return new MailAiSummary(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getObject("message_id", UUID.class), content(rs.getString("summary_json")), rs.getString("model"),
                rs.getBoolean("source_truncated"), generatedAt == null ? null : generatedAt.toInstant());
    }

    private PGobject json(MailAiSummary.Content content) {
        try {
            PGobject result = new PGobject();
            result.setType("jsonb");
            result.setValue(objectMapper.writeValueAsString(content));
            return result;
        } catch (SQLException | JsonProcessingException exception) {
            throw new IllegalStateException("无法保存 AI 邮件总结", exception);
        }
    }

    private MailAiSummary.Content content(String json) {
        try {
            return objectMapper.readValue(json, MailAiSummary.Content.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法读取 AI 邮件总结", exception);
        }
    }
}
