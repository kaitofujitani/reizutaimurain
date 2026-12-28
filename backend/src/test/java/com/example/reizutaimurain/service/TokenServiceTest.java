package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.reizutaimurain.repository.TokenMapper;
import com.example.reizutaimurain.security.JwtProperties;
import com.example.reizutaimurain.security.JwtTokenProvider;
import com.example.reizutaimurain.security.JwtTokenProvider.AccessToken;
import com.example.reizutaimurain.service.TokenService.Tokens;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** トークンの発行・再発行・ログアウト（docs/api.md「5. ログインの仕組み」）の単体テスト */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    private static final long ME = 1L;

    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private TokenMapper tokenMapper;

    private TokenService tokenService;

    @BeforeEach
    void setUp() {
        // JwtProperties は値を持つだけなので、モックにせず本物を渡す
        tokenService = new TokenService(jwtTokenProvider, tokenMapper,
                new JwtProperties("", Duration.ofMinutes(5), Duration.ofMinutes(30)));
    }

    @Test
    void 発行するとき_リフレッシュトークンはハッシュだけを30分の期限で保存する() {
        when(jwtTokenProvider.createAccessToken(ME)).thenReturn("access");
        Instant before = Instant.now();

        Tokens tokens = tokenService.issue(ME);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Instant> expiresAt = ArgumentCaptor.forClass(Instant.class);
        verify(tokenMapper).insertRefreshToken(hash.capture(), eq(ME), expiresAt.capture());
        assertThat(tokens.accessToken()).isEqualTo("access");
        assertThat(hash.getValue()).isEqualTo(TokenService.hash(tokens.refreshToken())).isNotEqualTo(tokens.refreshToken());
        assertThat(expiresAt.getValue())
                .isBetween(before.plus(Duration.ofMinutes(30)), Instant.now().plus(Duration.ofMinutes(30)));
    }

    @Test
    void 再発行すると_新しいリフレッシュトークンに変わる() {
        when(tokenMapper.deleteValidRefreshToken(eq(TokenService.hash("old")), any())).thenReturn(Optional.of(ME));
        when(jwtTokenProvider.createAccessToken(ME)).thenReturn("access");

        Optional<Tokens> tokens = tokenService.refresh("old");

        assertThat(tokens).hasValueSatisfying(t -> assertThat(t.refreshToken()).isNotEqualTo("old"));
    }

    @Test
    void 期限切れや使用済みなら_再発行しない() {
        when(tokenMapper.deleteValidRefreshToken(anyString(), any())).thenReturn(Optional.empty());

        assertThat(tokenService.refresh("used")).isEmpty();

        verify(tokenMapper, never()).insertRefreshToken(any(), anyLong(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void リフレッシュトークンがなければ_DBを見ずに断る(String token) {
        assertThat(tokenService.refresh(token)).isEmpty();
        verifyNoInteractions(tokenMapper);
    }

    @Test
    void ログアウトすると_リフレッシュトークンを消し_アクセストークンを使えないよう記録する() {
        AccessToken access = new AccessToken(ME, UUID.randomUUID(), Instant.now().plusSeconds(60));
        when(jwtTokenProvider.parse("access")).thenReturn(Optional.of(access));

        tokenService.revoke("access", "refresh");

        verify(tokenMapper).deleteRefreshToken(TokenService.hash("refresh"));
        verify(tokenMapper).insertRevokedAccessToken(access.jti(), access.expiresAt());
    }

    @Test
    void アクセストークンが期限切れでも_ログアウトできる() {
        when(jwtTokenProvider.parse("expired")).thenReturn(Optional.empty());

        tokenService.revoke("expired", null);

        verifyNoInteractions(tokenMapper);
    }
}
