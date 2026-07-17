package com.supermail.ai.summary;

import com.supermail.ai.summary.dto.MailSummaryResponse;
import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/messages/{messageId}/ai-summary")
public class MailSummaryController {
    private final MailSummaryService service;
    private final AuthRepository users;

    public MailSummaryController(MailSummaryService service, AuthRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    MailSummaryResponse get(@PathVariable UUID messageId, Authentication authentication) {
        return service.get(userId(authentication), messageId);
    }

    @PostMapping
    MailSummaryResponse generate(@PathVariable UUID messageId, Authentication authentication) {
        return service.generate(userId(authentication), messageId, false);
    }

    @PostMapping("/regenerate")
    MailSummaryResponse regenerate(@PathVariable UUID messageId, Authentication authentication) {
        return service.generate(userId(authentication), messageId, true);
    }

    private UUID userId(Authentication authentication) {
        return users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
    }
}
