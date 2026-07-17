package com.supermail.auth;

import com.supermail.auth.dto.LoginRequest;
import com.supermail.auth.dto.RegisterRequest;
import com.supermail.auth.dto.SessionResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.web.csrf.CsrfToken;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    public AuthController(AuthService authService) { this.authService = authService; }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    SessionResponse register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response) {
        SessionResponse session = authService.register(request.email(), request.password());
        addSessionCookie(response, authService.createSession(session));
        return session;
    }

    @PostMapping("/login")
    SessionResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        SessionResponse session = authService.login(request.email(), request.password());
        addSessionCookie(response, authService.createSession(session));
        return session;
    }

    @GetMapping("/session")
    SessionResponse session(HttpServletRequest request) {
        for (Cookie cookie : request.getCookies() == null ? new Cookie[0] : request.getCookies()) {
            if ("SUPERMAIL_SESSION".equals(cookie.getName())) return authService.session(cookie.getValue());
        }
        throw new com.supermail.common.api.AuthException();
    }

    @GetMapping("/csrf")
    String csrf(CsrfToken token) {
        return token.getToken();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request, HttpServletResponse response) {
        for (Cookie cookie : request.getCookies() == null ? new Cookie[0] : request.getCookies()) {
            if ("SUPERMAIL_SESSION".equals(cookie.getName())) {
                authService.deleteSession(cookie.getValue());
            }
        }
        Cookie expired = new Cookie("SUPERMAIL_SESSION", "");
        expired.setHttpOnly(true);
        expired.setPath("/");
        expired.setMaxAge(0);
        response.addCookie(expired);
    }

    private void addSessionCookie(HttpServletResponse response, String value) {
        Cookie cookie = new Cookie("SUPERMAIL_SESSION", value);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(86400);
        response.addCookie(cookie);
    }
}
