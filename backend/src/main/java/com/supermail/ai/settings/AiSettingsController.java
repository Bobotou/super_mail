package com.supermail.ai.settings;

import com.supermail.ai.settings.dto.AiSettingsRequest;
import com.supermail.ai.settings.dto.AiSettingsResponse;
import com.supermail.ai.settings.dto.AiConnectionTestResponse;
import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AiSettingsController {
    private final AiSettingsService service;
    private final AuthRepository users;

    public AiSettingsController(AiSettingsService service, AuthRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/api/v1/ai/settings")
    AiSettingsResponse get(Authentication authentication) {
        return service.get(currentUserId(authentication));
    }

    @PutMapping("/api/v1/ai/settings")
    AiSettingsResponse save(@Valid @RequestBody AiSettingsRequest request, Authentication authentication) {
        return service.save(currentUserId(authentication), request);
    }

    @PostMapping("/api/v1/ai/settings/test")
    AiConnectionTestResponse test(@Valid @RequestBody AiSettingsRequest request, Authentication authentication) {
        return service.test(currentUserId(authentication), request);
    }

    private UUID currentUserId(Authentication authentication) {
        return users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
    }
}
