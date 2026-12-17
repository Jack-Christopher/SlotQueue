package com.slotqueue.tenant;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtService {

    private final SecretKey key = Keys.hmacShaKeyFor("slotqueue-demo-secret-do-not-use-in-production".getBytes());

    public String createToken(UUID tenantId, UUID userId, String role) {
        return Jwts.builder()
            .setSubject(userId.toString())
            .claim("tenantId", tenantId.toString())
            .claim("role", role)
            .setIssuedAt(new Date())
            .setExpiration(new Date(System.currentTimeMillis() + 1000L * 60 * 60 * 8))
            .signWith(key, SignatureAlgorithm.HS256)
            .compact();
    }

    public boolean validate(String token) {
        try {
            Jwts.parser().setSigningKey(key).build().parseClaimsJws(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public String getRole(String token) {
        Claims c = Jwts.parser().setSigningKey(key).build().parseClaimsJws(token).getBody();
        return c.get("role", String.class);
    }

    public UUID getTenantId(String token) {
        Claims c = Jwts.parser().setSigningKey(key).build().parseClaimsJws(token).getBody();
        return UUID.fromString(c.get("tenantId", String.class));
    }
}
