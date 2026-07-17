package com.supermail.ai.polish;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

@Component
public class PolishedHtmlSanitizer {
    private static final Safelist SAFE_HTML = Safelist.none()
            .addTags("p", "br", "strong", "b", "em", "i", "u", "a", "div", "span", "table", "thead", "tbody", "tr", "th", "td")
            .addAttributes("a", "href")
            .addProtocols("a", "href", "http", "https", "mailto");

    public String sanitize(String html) {
        return Jsoup.clean(html == null ? "" : html, SAFE_HTML);
    }
}
