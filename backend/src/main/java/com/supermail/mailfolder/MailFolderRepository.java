package com.supermail.mailfolder;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MailFolderRepository {
    private final JdbcTemplate jdbc;

    public MailFolderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void replaceForAccount(UUID accountId, List<MailFolder> folders) {
        jdbc.update("DELETE FROM mail_folders WHERE account_id = ?", accountId);
        for (MailFolder folder : folders) {
            jdbc.update("INSERT INTO mail_folders (id, account_id, provider_id, name, role) VALUES (?, ?, ?, ?, ?)",
                    folder.id(), accountId, folder.providerId(), folder.name(), folder.role());
        }
    }

    public List<MailFolder> findAllByUserId(UUID userId) {
        return jdbc.query("SELECT f.id, f.account_id, f.provider_id, f.name, f.role FROM mail_folders f "
                        + "JOIN mail_accounts a ON a.id = f.account_id WHERE a.user_id = ? ORDER BY f.name",
                (rs, row) -> new MailFolder(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
                        rs.getString("provider_id"), rs.getString("name"), rs.getString("role")), userId);
    }
}
