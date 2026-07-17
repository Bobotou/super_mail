package com.supermail.ai.polish;

import com.supermail.ai.polish.dto.PolishRequest;
import com.supermail.ai.polish.dto.PolishResponse;
import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MailPolishController {
    private final MailPolishAgent agent;
    private final AuthRepository users;

    public MailPolishController(MailPolishAgent agent, AuthRepository users) {
        this.agent = agent;
        this.users = users;
    }

    @PostMapping("/api/v1/ai/polish")
    PolishResponse polish(@Valid @RequestBody PolishRequest request, Authentication authentication) {
        return agent.polish(currentUserId(authentication), request);
    }

    private UUID currentUserId(Authentication authentication) {
        return users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
    }
}
