package com.example.reizutaimurain.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** refresh_tokens・revoked_access_tokens の SQL のテスト */
class TokenMapperTest extends MapperTest {

    private static final Instant NOW = Instant.parse("2026-12-28T00:00:00Z");
    private static final String HASH = "a".repeat(64);
    private static final String OTHER_HASH = "b".repeat(64);

    @Autowired
    private TokenMapper tokenMapper;

    private long me;

    @BeforeEach
    void setUp() {
        me = user("me");
    }

    @Test
    void リフレッシュトークンは1回だけ使える() {
        tokenMapper.insertRefreshToken(HASH, me, NOW.plusSeconds(1));

        assertThat(tokenMapper.deleteValidRefreshToken(HASH, NOW)).contains(me);
        assertThat(tokenMapper.deleteValidRefreshToken(HASH, NOW)).isEmpty();
    }

    @Test
    void 期限ちょうどのリフレッシュトークンは使えない() {
        tokenMapper.insertRefreshToken(HASH, me, NOW);

        assertThat(tokenMapper.deleteValidRefreshToken(HASH, NOW)).isEmpty();
    }

    @Test
    void ログアウトしたリフレッシュトークンだけを消す() {
        tokenMapper.insertRefreshToken(HASH, me, NOW.plusSeconds(1));
        tokenMapper.insertRefreshToken(OTHER_HASH, me, NOW.plusSeconds(1));

        tokenMapper.deleteRefreshToken(HASH);

        assertThat(tokenMapper.deleteValidRefreshToken(HASH, NOW)).isEmpty();
        assertThat(tokenMapper.deleteValidRefreshToken(OTHER_HASH, NOW)).contains(me);
    }

    @Test
    void 同じアクセストークンで2回ログアウトしても_エラーにならない() {
        UUID jti = UUID.randomUUID();
        assertThat(tokenMapper.isAccessTokenRevoked(jti)).isFalse();

        tokenMapper.insertRevokedAccessToken(jti, NOW);
        tokenMapper.insertRevokedAccessToken(jti, NOW);

        assertThat(tokenMapper.isAccessTokenRevoked(jti)).isTrue();
    }

    @Test
    void 期限が過ぎた記録だけを消す() {
        tokenMapper.insertRefreshToken(HASH, me, NOW);
        tokenMapper.insertRefreshToken(OTHER_HASH, me, NOW.plusSeconds(1));
        UUID valid = UUID.randomUUID();
        tokenMapper.insertRevokedAccessToken(UUID.randomUUID(), NOW);
        tokenMapper.insertRevokedAccessToken(valid, NOW.plusSeconds(1));

        assertThat(tokenMapper.deleteExpiredRefreshTokens(NOW)).isEqualTo(1);
        assertThat(tokenMapper.deleteExpiredRevokedAccessTokens(NOW)).isEqualTo(1);

        assertThat(tokenMapper.isAccessTokenRevoked(valid)).isTrue();
        assertThat(count("refresh_tokens")).isEqualTo(1);
    }
}
