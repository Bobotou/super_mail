package com.supermail.auth;

import com.supermail.auth.dto.SessionResponse;
import com.supermail.common.api.AuthException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private static final Duration SESSION_TTL = Duration.ofHours(24);
    private final AuthRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;

    public AuthService(AuthRepository repository, PasswordEncoder passwordEncoder, StringRedisTemplate redis) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
    }

    public SessionResponse register(String email, String password) {
        if (repository.findByEmail(email).isPresent()) {
            throw AuthException.emailAlreadyRegistered();
        }
        User user = repository.insert(User.newUser(email, passwordEncoder.encode(password)));
        return new SessionResponse(user.id(), user.email());
    }

    public SessionResponse login(String email, String password) {
        User user = repository.findByEmail(email).filter(found -> passwordEncoder.matches(password, found.passwordHash()))
                .orElseThrow(AuthException::new);
        return new SessionResponse(user.id(), user.email());
    }

    public String createSession(SessionResponse session) {
        String id = UUID.randomUUID().toString();
        redis.opsForValue().set("session:" + id, session.userId() + "|" + session.email(), SESSION_TTL);
        return id;
    }

    public SessionResponse session(String id) {
        String value = redis.opsForValue().get("session:" + id);
        if (value == null) throw new AuthException();
        String[] parts = value.split("\\|", 2);
        return new SessionResponse(UUID.fromString(parts[0]), parts[1]);
    }

    public void deleteSession(String id) {
        redis.delete("session:" + id);
    }
}
