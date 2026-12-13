package com.bharat.ticketbook.auth;

import com.bharat.ticketbook.config.JwtProperties;
import com.bharat.ticketbook.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;

    public TokenResponse issue(User user) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ticketbook")
                .issuedAt(now)
                .expiresAt(now.plus(jwtProperties.ttl()))
                .subject(user.getId().toString())          // who: the user's UUID
                .claim("role", user.getRole().name())      // read by SecurityConfig's converter
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new TokenResponse(token, "Bearer", jwtProperties.ttl().toSeconds());
    }
}