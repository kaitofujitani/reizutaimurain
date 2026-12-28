package com.example.reizutaimurain.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.DuplicateUserException;
import com.example.reizutaimurain.service.TokenService.Tokens;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/** 登録・ログイン・ログアウト・再発行（A1〜A3・A24）の単体テスト */
class AuthControllerTest extends ControllerUnitTest {

    private static final String SIGNUP = """
            {"username": "yamada", "displayName": "山田", "email": "yamada@example.com", "password": "password123"}
            """;
    private static final String LOGIN = """
            {"email": "yamada@example.com", "password": "password123"}
            """;

    private static Authentication authenticated() {
        return UsernamePasswordAuthenticationToken.authenticated(new LoginUser(ME, null), null, List.of());
    }

    private void tokensIssued() {
        when(tokenService.issue(ME)).thenReturn(new Tokens("access", "refresh"));
        when(authService.findMe(ME)).thenReturn(Optional.of(new MeResponse("yamada", "山田", null, null)));
    }

    @Test
    void A1_登録すると201で_トークンはHttpOnlyのCookieで渡す() throws Exception {
        when(authService.signup(any())).thenReturn(authenticated());
        tokensIssued();

        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(SIGNUP).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("yamada"))
                .andExpect(cookie().value("ACCESS_TOKEN", "access"))
                .andExpect(cookie().httpOnly("ACCESS_TOKEN", true))
                .andExpect(cookie().value("REFRESH_TOKEN", "refresh"))
                .andExpect(cookie().httpOnly("REFRESH_TOKEN", true));
    }

    @Test
    void A1_ルール違反は400で_全部の欄の理由を返し_登録しない() throws Exception {
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username": "ab", "displayName": "", "email": "yamada", "password": "1234567"}
                        """).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.username").value("3〜15文字の英数字と _ で入力してください"))
                .andExpect(jsonPath("$.fields.displayName").value("1〜50文字で入力してください"))
                .andExpect(jsonPath("$.fields.email").value("メールアドレスの形で入力してください"))
                .andExpect(jsonPath("$.fields.password").value("8文字以上で入力してください"));
        verifyNoInteractions(authService);
    }

    @ParameterizedTest
    // NBSP・BOM・全角スペースと NBSP
    @ValueSource(strings = {"\u00A0", "\uFEFF", "\u3000\u00A0"})
    void A1_見た目が空の表示名は400で_登録しない(String displayName) throws Exception {
        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(SIGNUP.replace("山田", displayName)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.displayName").value("1〜50文字で入力してください"));
        verifyNoInteractions(authService);
    }

    @Test
    void A1_すでに使われていれば409で_欄ごとの理由を返す() throws Exception {
        when(authService.signup(any())).thenThrow(new DuplicateUserException(Map.of("username", "すでに使われています")));

        mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(SIGNUP).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fields.username").value("すでに使われています"));
    }

    @Test
    void A2_ログインすると200で_トークンをCookieで渡す() throws Exception {
        when(authService.login(any())).thenReturn(authenticated());
        tokensIssued();

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(cookie().value("ACCESS_TOKEN", "access"));
    }

    @Test
    void A2_違っていれば401で_どちらが違うかは教えない() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("bad credentials"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN).with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("メールアドレスまたはパスワードが違います"))
                .andExpect(cookie().doesNotExist("ACCESS_TOKEN"));
    }

    @Test
    void A3_ログアウトすると204で_トークンを使えなくしてCookieを消す() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("ACCESS_TOKEN", "access"), new Cookie("REFRESH_TOKEN", "refresh")).with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("ACCESS_TOKEN", 0))
                .andExpect(cookie().maxAge("REFRESH_TOKEN", 0));

        verify(tokenService).revoke("access", "refresh");
    }

    @Test
    void A24_再発行すると204で_新しいトークンをCookieで渡す() throws Exception {
        when(tokenService.refresh("refresh")).thenReturn(Optional.of(new Tokens("access2", "refresh2")));

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("REFRESH_TOKEN", "refresh")).with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value("ACCESS_TOKEN", "access2"))
                .andExpect(cookie().value("REFRESH_TOKEN", "refresh2"));
    }

    @Test
    void A24_再発行できなければ401で_Cookieを消す() throws Exception {
        when(tokenService.refresh(null)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/auth/refresh").with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().maxAge("REFRESH_TOKEN", 0));
    }
}
