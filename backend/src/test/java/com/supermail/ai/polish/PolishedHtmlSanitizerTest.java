package com.supermail.ai.polish;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PolishedHtmlSanitizerTest {
    private final PolishedHtmlSanitizer sanitizer = new PolishedHtmlSanitizer();

    @Test
    void retainsOnlySafeRichTextAndLinks() {
        String sanitized = sanitizer.sanitize("""
                <p onclick=\"alert(1)\"><strong>Bold</strong><em>Italic</em><u>Underline</u>
                <a href=\"https://example.com\" onmouseover=\"alert(1)\">safe</a>
                <a href=\"javascript:alert(1)\">unsafe</a></p>
                <table><thead><tr><th>Header</th></tr></thead><tbody><tr><td>Cell</td></tr></tbody></table>
                <script>alert(1)</script><style>body { display:none }</style><img src=\"https://example.com/x.png\">
                """);

        assertThat(sanitized).contains("<p>", "<strong>Bold</strong>", "<em>Italic</em>", "<u>Underline</u>")
                .contains("<a href=\"https://example.com\">safe</a>")
                .contains("<table>", "<thead>", "<tbody>", "<tr>", "<th>Header</th>", "<td>Cell</td>")
                .doesNotContain("script", "style", "img", "onclick", "onmouseover", "javascript:");
    }
}
