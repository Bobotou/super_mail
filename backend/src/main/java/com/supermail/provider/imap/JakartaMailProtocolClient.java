package com.supermail.provider.imap;

import com.supermail.account.ImapSmtpCredentials;
import java.util.Properties;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.Transport;
import jakarta.mail.Folder;
import jakarta.mail.Flags;
import jakarta.mail.Message;
import jakarta.mail.UIDFolder;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

final class JakartaMailProtocolClient implements MailProtocolClient {
    @Override
    public void validate(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials) throws MessagingException {
        Session session = Session.getInstance(properties());
        validateImap(session, settings, credentials);
        validateSmtp(session, settings, credentials);
    }

    @Override
    public List<DiscoveredFolder> discoverFolders(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)
            throws MessagingException {
        Session session = Session.getInstance(properties());
        Store store = session.getStore("imaps");
        try {
            store.connect(settings.imapHost(), settings.imapPort(), credentials.username(), credentials.password());
            return Arrays.stream(store.getDefaultFolder().list("*")).map(folder -> new DiscoveredFolder(
                    folder.getFullName(), folder.getName())).toList();
        } finally {
            if (store.isConnected()) {
                store.close();
            }
        }
    }

    @Override
    public List<InboundMessage> readInbox(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials,
            int limit) throws MessagingException {
        Session session = Session.getInstance(properties());
        Store store = session.getStore("imaps");
        Folder inbox = null;
        try {
            store.connect(settings.imapHost(), settings.imapPort(), credentials.username(), credentials.password());
            inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);
            int count = inbox.getMessageCount();
            if (count == 0) return List.of();
            int start = Math.max(1, count - Math.max(1, limit) + 1);
            Message[] messages = inbox.getMessages(start, count);
            UIDFolder uidFolder = (UIDFolder) inbox;
            java.util.ArrayList<InboundMessage> result = new java.util.ArrayList<>();
            for (int index = messages.length - 1; index >= 0; index--) {
                Message message = messages[index];
                MailContent content = MimeMessageParser.parse(message);
                result.add(new InboundMessage(uidFolder.getUID(message), MailHeaderDecoder.format(message.getFrom()),
                        MailHeaderDecoder.format(message.getRecipients(Message.RecipientType.TO)),
                        MailHeaderDecoder.decodeText(message.getSubject()), content.bodyText(), content.bodyHtml(),
                        instant(message.getSentDate()), message.isSet(Flags.Flag.SEEN)));
            }
            return result;
        } finally {
            if (inbox != null && inbox.isOpen()) inbox.close(false);
            if (store.isConnected()) store.close();
        }
    }

    @Override
    public void send(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials, OutboundMessage message)
            throws MessagingException {
        Session session = Session.getInstance(properties());
        MimeMessage mimeMessage = new MimeMessage(session);
        mimeMessage.setFrom(new InternetAddress(message.fromAddress()));
        mimeMessage.setRecipients(Message.RecipientType.TO, InternetAddress.parse(message.toAddress()));
        setRecipients(mimeMessage, Message.RecipientType.CC, message.ccAddress());
        setRecipients(mimeMessage, Message.RecipientType.BCC, message.bccAddress());
        mimeMessage.setSubject(message.subject(), StandardCharsets.UTF_8.name());
        if (message.bodyHtml() == null || message.bodyHtml().isBlank()) {
            mimeMessage.setText(message.bodyText(), StandardCharsets.UTF_8.name());
        } else {
            MimeBodyPart plainPart = new MimeBodyPart();
            plainPart.setText(message.bodyText(), StandardCharsets.UTF_8.name());
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(message.bodyHtml(), "text/html; charset=" + StandardCharsets.UTF_8.name());
            MimeMultipart content = new MimeMultipart("alternative");
            content.addBodyPart(plainPart);
            content.addBodyPart(htmlPart);
            mimeMessage.setContent(content);
        }
        Transport transport = session.getTransport("smtps");
        try {
            transport.connect(settings.smtpHost(), settings.smtpPort(), credentials.username(), credentials.password());
            transport.sendMessage(mimeMessage, mimeMessage.getAllRecipients());
        } finally {
            if (transport.isConnected()) transport.close();
        }
    }

    private void setRecipients(MimeMessage message, Message.RecipientType type, String addresses)
            throws MessagingException {
        if (addresses != null && !addresses.isBlank()) {
            message.setRecipients(type, InternetAddress.parse(addresses));
        }
    }

    private void validateImap(Session session, ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)
            throws MessagingException {
        Store store = session.getStore("imaps");
        try {
            store.connect(settings.imapHost(), settings.imapPort(), credentials.username(), credentials.password());
            store.getDefaultFolder().exists();
        } finally {
            if (store.isConnected()) {
                store.close();
            }
        }
    }

    private void validateSmtp(Session session, ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)
            throws MessagingException {
        Transport transport = session.getTransport("smtps");
        try {
            transport.connect(settings.smtpHost(), settings.smtpPort(), credentials.username(), credentials.password());
        } finally {
            if (transport.isConnected()) {
                transport.close();
            }
        }
    }

    private static Properties properties() {
        Properties properties = new Properties();
        properties.put("mail.imaps.ssl.enable", "true");
        properties.put("mail.smtps.ssl.enable", "true");
        properties.put("mail.imaps.connectiontimeout", "10000");
        properties.put("mail.imaps.timeout", "10000");
        properties.put("mail.smtps.connectiontimeout", "10000");
        properties.put("mail.smtps.timeout", "10000");
        return properties;
    }

    private Instant instant(java.util.Date date) {
        return date == null ? Instant.now() : date.toInstant();
    }
}
