package com.centauri.securemessage.service;

import com.centauri.securemessage.config.SecurityConfig;
import com.centauri.securemessage.dto.LoginRequest;
import com.centauri.securemessage.dto.LoginResponse;
import com.centauri.securemessage.entity.UserStatus;
import com.centauri.securemessage.exception.InvalidCredentialsException;
import com.centauri.securemessage.repository.UserRepository;
import com.centauri.securemessage.util.Addresses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final Clock clock;
    private final Duration ttl;
    /** Checked when there is no real hash, so an unknown address takes as long as a wrong password. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder tokens, Clock clock,
                       @Value("${app.auth.token-ttl}") Duration ttl) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
        this.ttl = ttl;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    public LoginResponse login(LoginRequest request) {
        var user = users.findByAddress(Addresses.normalize(request.address())).orElse(null);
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
}
