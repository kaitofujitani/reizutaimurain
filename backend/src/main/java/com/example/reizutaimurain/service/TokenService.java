package com.example.reizutaimurain.service;

import com.example.reizutaimurain.repository.TokenMapper;
import com.example.reizutaimurain.security.JwtProperties;
import com.example.reizutaimurain.security.JwtTokenProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * トークンの発行・再発行・ログアウト（docs/api.md「5. ログインの仕組み」）
 * <ul>
 *   <li>アクセストークン：JWT、期限5分。DB には保存しない</li>
 *   <li>リフレッシュトークン：ランダムな UUID、期限30分。DB には SHA-256 のハッシュだけを保存し、再発行のたびに作り直す</li>
 *   <li>ログアウト：リフレッシュトークンを消し、アクセストークンの番号（jti）を期限まで記録して断る</li>
 * </ul>
 */
@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenMapper tokenMapper;
    private final JwtProperties properties;

    public TokenService(JwtTokenProvider jwtTokenProvider, TokenMapper tokenMapper, JwtProperties properties) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenMapper = tokenMapper;
        this.properties = properties;
    }

    /** ログイン・登録のときに、2つのトークンを作る */
    @Transactional
    public Tokens issue(long userId) {
        String refreshToken = UUID.randomUUID().toString(); // 中身は SecureRandom で作られる
        tokenMapper.insertRefreshToken(hash(refreshToken), userId, Instant.now().plus(properties.refreshTokenTtl()));
        return new Tokens(jwtTokenProvider.createAccessToken(userId), refreshToken);
    }

    /**
     * リフレッシュトークンで2つのトークンを作り直す。古いリフレッシュトークンは使い切りで消す。
     * 期限切れ・使用済み・ログアウト済みなら空
     */
    @Transactional
    public Optional<Tokens> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return Optional.empty();
        }
        return tokenMapper.deleteValidRefreshToken(hash(refreshToken), Instant.now())
                .map(this::issue);
    }

    /** ログアウト：リフレッシュトークンを消し、アクセストークンを期限まで使えないように記録する */
    @Transactional
    public void revoke(String accessToken, String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            tokenMapper.deleteRefreshToken(hash(refreshToken));
        }
        jwtTokenProvider.parse(accessToken)
                .ifPresent(token -> tokenMapper.insertRevokedAccessToken(token.jti(), token.expiresAt()));
    }

    /** アクセストークンがログアウト済みか */
    public boolean isRevoked(UUID jti) {
        return tokenMapper.isAccessTokenRevoked(jti);
    }

    /** 期限が過ぎた記録を消す（10分ごと）。期限が過ぎたトークンは、記録がなくても使えない */
    @Scheduled(fixedDelayString = "PT10M")
    public void deleteExpired() {
        Instant now = Instant.now();
        int refresh = tokenMapper.deleteExpiredRefreshTokens(now);
        int revoked = tokenMapper.deleteExpiredRevokedAccessTokens(now);
        if (refresh + revoked > 0) {
            log.atInfo()
                    .addKeyValue("refresh_tokens", refresh)
                    .addKeyValue("revoked_access_tokens", revoked)
                    .log("期限切れのトークンの記録を消しました");
        }
    }

    /** リフレッシュトークンは DB に SHA-256 のハッシュ（16進64文字）で保存する */
    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 画面に Cookie で渡す2つのトークン */
    public record Tokens(String accessToken, String refreshToken) {
    }
}
