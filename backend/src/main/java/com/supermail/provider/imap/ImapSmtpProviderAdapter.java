package com.supermail.provider.imap;

import com.supermail.account.ImapSmtpCredentials;
import com.supermail.account.ProviderType;
import com.supermail.provider.MailProviderAdapter;
import com.supermail.provider.ProviderConnectionException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ImapSmtpProviderAdapter implements MailProviderAdapter {
    private final MailProtocolClient client;

    public ImapSmtpProviderAdapter() {
        this(new JakartaMailProtocolClient());
    }

    ImapSmtpProviderAdapter(MailProtocolClient client) {
        this.client = client;
    }

    @Override
    public ProviderType type() {
        return ProviderType.IMAP_SMTP;
    }

    @Override
    public void validate(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials) {
        try {
            client.validate(settings, credentials);
        } catch (AuthenticationFailedException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.AUTHENTICATION_FAILED,
                    "无法通过邮箱服务商认证。", exception);
        } catch (MessagingException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.INVALID_CONFIGURATION,
                    "无法连接到邮箱服务商。", exception);
        }
    }

    public List<DiscoveredFolder> discoverFolders(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials) {
        try {
            return client.discoverFolders(settings, credentials);
        } catch (AuthenticationFailedException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.AUTHENTICATION_FAILED,
                    "无法通过邮箱服务商认证。", exception);
        } catch (MessagingException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.INVALID_CONFIGURATION,
                    "无法连接到邮箱服务商。", exception);
        }
    }

    public List<InboundMessage> readInbox(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials,
            int limit) {
        try {
            return client.readInbox(settings, credentials, limit);
        } catch (AuthenticationFailedException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.AUTHENTICATION_FAILED,
                    "无法通过邮箱服务商认证。", exception);
        } catch (MessagingException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.INVALID_CONFIGURATION,
                    "无法连接到邮箱服务商。", exception);
        }
    }

    public void send(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials, OutboundMessage message) {
        try {
            client.send(settings, credentials, message);
        } catch (AuthenticationFailedException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.AUTHENTICATION_FAILED,
                    "无法通过邮箱服务商认证。", exception);
        } catch (MessagingException exception) {
            throw new ProviderConnectionException(ProviderConnectionException.Reason.INVALID_CONFIGURATION,
                    "无法连接到邮箱服务商。", exception);
        }
    }
}
