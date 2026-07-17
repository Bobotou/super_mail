package com.supermail.mailfolder;

import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/folders")
public class MailFolderController {
    private final MailFolderRepository folders;
    private final AuthRepository users;

    public MailFolderController(MailFolderRepository folders, AuthRepository users) {
        this.folders = folders;
        this.users = users;
    }

    @GetMapping
    List<MailFolder> list(Authentication authentication) {
        java.util.UUID userId = users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
        return folders.findAllByUserId(userId);
    }
}
