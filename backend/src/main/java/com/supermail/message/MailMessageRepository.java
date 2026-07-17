package com.supermail.message;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MailMessageRepository {
    private final JdbcTemplate jdbc;

    public MailMessageRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void upsertInbox(MailMessage message) {
        jdbc.update("""
                INSERT INTO mail_messages (id, account_id, folder, provider_uid, from_address, to_addresses, subject, body_text, body_html, sent_at, received_at, is_read)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (account_id, folder, provider_uid) DO UPDATE SET
                    from_address = EXCLUDED.from_address,
                    to_addresses = EXCLUDED.to_addresses,
                    subject = EXCLUDED.subject,
                    body_text = EXCLUDED.body_text,
                    body_html = EXCLUDED.body_html,
                    sent_at = EXCLUDED.sent_at,
                    received_at = EXCLUDED.received_at,
                    is_read = EXCLUDED.is_read,
                    updated_at = CURRENT_TIMESTAMP
                """, values(message));
    }

    public MailMessage insertSent(MailMessage message) {
        jdbc.update("""
                INSERT INTO mail_messages (id, account_id, folder, provider_uid, from_address, to_addresses, subject, body_text, body_html, sent_at, received_at, is_read)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, values(message));
        return message;
    }

    public List<MailMessage> listByUser(UUID userId, MailFolderType folder, UUID accountId) {
        return jdbc.query("""
                SELECT m.* FROM mail_messages m
                JOIN mail_accounts a ON a.id = m.account_id
                WHERE a.user_id = ? AND m.account_id = ? AND m.folder = ?
                ORDER BY COALESCE(m.received_at, m.sent_at) DESC
                """, (rs, row) -> map(rs), userId, accountId, folder.name());
    }

    public Optional<MailMessage> findByIdForUser(UUID userId, UUID messageId) {
        return jdbc.query("""
                SELECT m.* FROM mail_messages m
                JOIN mail_accounts a ON a.id = m.account_id
                WHERE a.user_id = ? AND m.id = ?
                """, (rs, row) -> map(rs), userId, messageId).stream().findFirst();
    }

    private Object[] values(MailMessage message) {
        return new Object[] { message.id(), message.accountId(), message.folder().name(), message.providerUid(),
                message.fromAddress(), message.toAddresses(), message.subject(), message.bodyText(),
                message.bodyHtml(),
                timestamp(message.sentAt()), timestamp(message.receivedAt()), message.isRead() };
    }

    private MailMessage map(ResultSet rs) throws SQLException {
        return new MailMessage(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
                MailFolderType.valueOf(rs.getString("folder")), rs.getObject("provider_uid", Long.class),
                rs.getString("from_address"), rs.getString("to_addresses"), rs.getString("subject"),
                rs.getString("body_text"), rs.getString("body_html"), instant(rs, "sent_at"),
                instant(rs, "received_at"), rs.getBoolean("is_read"));
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        var timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
