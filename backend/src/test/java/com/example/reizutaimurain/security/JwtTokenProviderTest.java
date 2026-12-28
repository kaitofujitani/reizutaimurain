package com.example.reizutaimurain.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** アクセストークン（docs/api.md「5. ログインの仕組み」）の単体テスト。鍵を渡さないので、作るたびに違う鍵になる */
class JwtTokenProviderTest {

    private final JwtTokenProvider provider = newProvider();

    private static JwtTokenProvider newProvider() {
        return new JwtTokenProvider(new JwtProperties("", Duration.ofMinutes(5), Duration.ofMinutes(30)));
    }

    @Test
    void 作ったトークンから_ユーザーと期限を読める() {
        Instant now = Instant.now();

        assertThat(provider.parse(provider.createAccessToken(7, now))).hasValueSatisfying(token -> {
            assertThat(token.userId()).isEqualTo(7);
            // JWT の日時は秒まで
            assertThat(token.expiresAt().getEpochSecond()).isEqualTo(now.plus(Duration.ofMinutes(5)).getEpochSecond());
        });
    }

    @Test
    void 期限が切れたトークンは断る() {
        assertThat(provider.parse(provider.createAccessToken(7, Instant.now().minus(Duration.ofMinutes(6))))).isEmpty();
    }

    @Test
    void 別の鍵で署名したトークンは断る() {
        assertThat(provider.parse(newProvider().createAccessToken(7))).isEmpty();
    }

    @Test
    void 中身を書き換えたトークンは断る() {
        // ほかの人のトークンの中身に、自分の署名を付けたもの
        String[] mine = provider.createAccessToken(7).split("\\.");
        String[] other = provider.createAccessToken(8).split("\\.");

        assertThat(provider.parse(mine[0] + "." + other[1] + "." + mine[2])).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "abc", "a.b.c"})
    void トークンの形でなければ断る(String token) {
        assertThat(provider.parse(token)).isEmpty();
    }
}
