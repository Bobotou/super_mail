package com.supermail.message;

import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import com.supermail.message.dto.MailMessageDetail;
import com.supermail.message.dto.MailMessageSummary;
import com.supermail.message.dto.SendMailRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/messages")
public class MailMessageController {
    private final MailMessageService service;
    private final AuthRepository users;

    public MailMessageController(MailMessageService service, AuthRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    List<MailMessageSummary> list(@RequestParam MailFolderType folder, @RequestParam UUID accountId,
            Authentication authentication) {
        return service.list(userId(authentication), folder, accountId);
    }

    @GetMapping("/{messageId}")
    MailMessageDetail detail(@PathVariable UUID messageId, Authentication authentication) {
        return service.detail(userId(authentication), messageId);
    }

    @PostMapping("/send")
    @ResponseStatus(HttpStatus.CREATED)
    MailMessageSummary send(@Valid @RequestBody SendMailRequest request, Authentication authentication) {
        return service.send(userId(authentication), request);
    }

    private UUID userId(Authentication authentication) {
        return users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
    }
}
