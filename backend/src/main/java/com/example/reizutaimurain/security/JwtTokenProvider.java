package com.example.reizutaimurain.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * アクセストークン（JWT）を作る・確かめる（docs/api.md「5. ログインの仕組み」）。
 * 中身はユーザーの id（sub）・トークンの番号（jti）・発行日時・期限。HS256 で署名する
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        if (properties.secret() == null || properties.secret().isBlank()) {
            log.warn("JWT_SECRET が設定されていないため、署名の鍵をその場で作りました（開発用）。本番では必ず設定してください");
            this.key = Jwts.SIG.HS256.key().build();
        } else {
            // 32 バイト（256 ビット）未満の鍵は jjwt が断る
            this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
        }
    }

    /** アクセストークンを作る。期限は今から app.jwt.access-token-ttl */
    public String createAccessToken(long userId) {
        return createAccessToken(userId, Instant.now());
    }

    /** 発行日時を指定してアクセストークンを作る（テストで期限切れのトークンを作るため） */
    public String createAccessToken(long userId, Instant issuedAt) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plus(properties.accessTokenTtl())))
                .signWith(key)
                .compact();
    }

    /** 署名と期限を確かめて中身を返す。正しくない・期限切れなら空 */
    public Optional<AccessToken> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (claims.getSubject() == null || claims.getId() == null || claims.getExpiration() == null) {
                return Optional.empty();
            }
            return Optional.of(new AccessToken(
                    Long.parseLong(claims.getSubject()),
                    UUID.fromString(claims.getId()),
                    claims.getExpiration().toInstant()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** アクセストークンの中身 */
    public record AccessToken(long userId, UUID jti, Instant expiresAt) {
    }
}
