package com.supermail.account;

import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@Testcontainers
class MailAccountRepositoryIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private AuthRepository users;
    @Autowired private MailAccountRepository accounts;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void storesAccountOnlyUnderItsOwner() {
        User owner = users.insert(User.newUser("owner@example.com", "hash"));
        User stranger = users.insert(User.newUser("stranger@example.com", "hash"));
        MailAccount account = accounts.insert(MailAccount.newAccount(owner.id(), ProviderType.IMAP_SMTP, "mail@example.com", "ciphertext"));

        assertThat(accounts.findById(owner.id(), account.id())).contains(account);
        assertThat(accounts.findById(stranger.id(), account.id())).isEmpty();
    }
}
