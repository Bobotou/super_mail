package com.supermail.account;

import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MailAccountRepository {
    private final JdbcTemplate jdbc;
    public MailAccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public MailAccount insert(MailAccount account) {
        try {
            jdbc.update("INSERT INTO mail_accounts (id, user_id, provider_type, email, status, encrypted_secret) VALUES (?, ?, ?, ?, ?, ?)",
                    account.id(), account.userId(), account.providerType().name(), account.email(), account.status().name(), account.encryptedSecret());
        } catch (DuplicateKeyException exception) {
            throw new MailAccountAlreadyConnectedException();
        }
        return account;
    }

    public Optional<MailAccount> findById(UUID userId, UUID accountId) {
        return jdbc.query("SELECT id, user_id, provider_type, email, status, encrypted_secret FROM mail_accounts WHERE user_id = ? AND id = ?",
                (rs, row) -> new MailAccount(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                        ProviderType.valueOf(rs.getString("provider_type")), rs.getString("email"),
                        AccountStatus.valueOf(rs.getString("status")), rs.getString("encrypted_secret")),
                userId, accountId).stream().findFirst();
    }

    public List<MailAccount> findAllByUserId(UUID userId) {
        return jdbc.query("SELECT id, user_id, provider_type, email, status, encrypted_secret FROM mail_accounts WHERE user_id = ? ORDER BY created_at DESC",
                (rs, row) -> new MailAccount(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                        ProviderType.valueOf(rs.getString("provider_type")), rs.getString("email"),
                        AccountStatus.valueOf(rs.getString("status")), rs.getString("encrypted_secret")),
                userId);
    }
}
