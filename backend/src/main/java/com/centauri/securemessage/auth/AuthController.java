package com.centauri.securemessage.auth;

import com.centauri.securemessage.SeedLoader;
import com.centauri.securemessage.UserRepository;
import com.centauri.securemessage.UserStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@RestController
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final Clock clock;
    private final Duration ttl;
    /** Checked when there is no real hash, so an unknown address takes as long as a wrong password. */
    private final String dummyHash;

    public AuthController(UserRepository users, PasswordEncoder passwords, JwtEncoder tokens, Clock clock,
                          @Value("${app.auth.token-ttl}") Duration ttl) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
        this.ttl = ttl;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @PostMapping("/auth/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        var user = users.findByAddress(SeedLoader.normalize(request.address())).orElse(null);
        String hash = user == null || user.getPasswordHash() == null ? dummyHash : user.getPasswordHash();
        boolean matches = passwords.matches(request.password(), hash);
        if (!matches || user == null || user.getPasswordHash() == null || user.getStatus() != UserStatus.ACTIVE) {
            throw new InvalidCredentialsException();
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = now.plus(ttl);
        var claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER)
                .subject(user.getId())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();
        String token = tokens.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new LoginResponse(token, expiresAt, user.getAddress(), user.getDisplayName());
    }

    /** 72 is the most BCrypt reads from a password. */
    record LoginRequest(@NotBlank @Size(max = 255) String address, @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "LoginRequest[redacted]";
        }
    }

    record LoginResponse(String token, Instant expiresAt, String address, String displayName) {
        @Override
        public String toString() {
            return "LoginResponse[redacted]";
        }
    }
}
