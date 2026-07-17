package com.supermail.provider.imap;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

final class MimeMessageParser {
    private MimeMessageParser() {
    }

    static MailContent parse(Part part) throws MessagingException {
        try {
            return parseContent(part);
        } catch (IOException exception) {
            throw new MessagingException("无法读取邮件正文", exception);
        }
    }

    private static MailContent parseContent(Part part) throws MessagingException, IOException {
        if (Message.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) return MailContent.empty();
        if (part.isMimeType("text/plain")) {
            return new MailContent(String.valueOf(part.getContent()).trim(), "");
        }
        if (part.isMimeType("text/html")) {
            String html = sanitize(String.valueOf(part.getContent()));
            return new MailContent(Jsoup.parse(html).text(), html);
        }
        if (part.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) part.getContent();
            MailContent result = MailContent.empty();
            for (int index = 0; index < multipart.getCount(); index++) {
                result = result.merge(parseContent(multipart.getBodyPart(index)));
            }
            return result;
        }
        Object content = part.getContent();
        if (content instanceof Part nestedPart) return parseContent(nestedPart);
        return MailContent.empty();
    }

    private static String sanitize(String html) {
        Document document = Jsoup.parse(html);
        document.select("script, form, iframe, frame, frameset, object, embed, base").remove();
        for (Element element : document.getAllElements()) {
            for (Attribute attribute : new ArrayList<>(element.attributes().asList())) {
                String key = attribute.getKey().toLowerCase(Locale.ROOT);
                String value = attribute.getValue().stripLeading().toLowerCase(Locale.ROOT);
                if (key.startsWith("on") || ((key.equals("href") || key.equals("src"))
                        && value.startsWith("javascript:"))) {
                    element.removeAttr(attribute.getKey());
                }
            }
        }
        document.outputSettings().prettyPrint(false);
        return document.outerHtml();
    }
}
