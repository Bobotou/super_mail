package com.supermail.provider.imap;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeUtility;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MimeMessageParserTest {
    private final Session session = Session.getInstance(new Properties());

    @Test
    void decodesGbkNamesAndMultipleAddresses() throws Exception {
        String sender = MimeUtility.encodeText("服务通知", "GBK", "B") + " <no-reply@example.com>";
        String recipients = MimeUtility.encodeText("安文", "GBK", "B") + " <a@example.com>, "
                + MimeUtility.encodeText("韩梅", "GBK", "B") + " <b@example.com>";

        assertThat(MailHeaderDecoder.decodeAddresses(sender)).isEqualTo("服务通知 <no-reply@example.com>");
        assertThat(MailHeaderDecoder.decodeAddresses(recipients))
                .isEqualTo("安文 <a@example.com>, 韩梅 <b@example.com>");
        assertThat(MailHeaderDecoder.decodeText(MimeUtility.encodeText("每日报表", "GBK", "B")))
                .isEqualTo("每日报表");
    }

    @Test
    void extractsAndSanitizesHtmlOnlyMail() throws Exception {
        MimeMessage message = new MimeMessage(session);
        message.setContent("""
                <html><head><style>table { color: #22463c; }</style></head><body>
                <table><tr><td>每日报表</td></tr></table>
                <img src="https://example.com/report.png" onerror="alert(1)">
                <script>alert(1)</script><form action="https://example.com"><button>提交</button></form>
                <a href="javascript:alert(1)">危险链接</a>
                </body></html>
                """, "text/html; charset=UTF-8");
        message.saveChanges();

        MailContent content = MimeMessageParser.parse(message);

        assertThat(content.bodyText()).contains("每日报表");
        assertThat(content.bodyHtml()).contains("<table", "<style>", "https://example.com/report.png");
        assertThat(content.bodyHtml()).doesNotContain("<script", "<form", "onerror", "javascript:");
    }

    @Test
    void keepsPlainAndHtmlAlternatives() throws Exception {
        MimeBodyPart plain = new MimeBodyPart();
        plain.setText("纯文本日报", StandardCharsets.UTF_8.name());
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<table><tr><td>HTML 日报</td></tr></table>", "text/html; charset=UTF-8");
        MimeMultipart alternatives = new MimeMultipart("alternative");
        alternatives.addBodyPart(plain);
        alternatives.addBodyPart(html);
        MimeMessage message = new MimeMessage(session);
        message.setContent(alternatives);
        message.saveChanges();

        MailContent content = MimeMessageParser.parse(message);

        assertThat(content.bodyText()).isEqualTo("纯文本日报");
        assertThat(content.bodyHtml()).contains("HTML 日报");
    }

    @Test
    void ignoresTextAttachmentsInMixedMail() throws Exception {
        MimeBodyPart body = new MimeBodyPart();
        body.setContent("<p>邮件正文</p>", "text/html; charset=UTF-8");
        MimeBodyPart attachment = new MimeBodyPart();
        attachment.setText("附件内容", StandardCharsets.UTF_8.name());
        attachment.setDisposition(Message.ATTACHMENT);
        attachment.setFileName("report.txt");
        MimeMultipart mixed = new MimeMultipart("mixed");
        mixed.addBodyPart(body);
        mixed.addBodyPart(attachment);
        MimeMessage message = new MimeMessage(session);
        message.setContent(mixed);
        message.saveChanges();

        MailContent content = MimeMessageParser.parse(message);

        assertThat(content.bodyText()).contains("邮件正文").doesNotContain("附件内容");
    }
}
