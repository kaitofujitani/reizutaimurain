package com.example.reizutaimurain.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.reizutaimurain.dto.FollowResponse;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.SearchPageResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.dto.UserProfileResponse;
import com.example.reizutaimurain.dto.UserSummaryResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

/** 自分の情報（A4・A17・A18）とユーザー（A15・A16・A19〜A23）の単体テスト */
class UserControllerTest extends ControllerUnitTest {

    private static final MeResponse YAMADA = new MeResponse("yamada", "山田", null, null);

    @Test
    void A4_ログイン中のユーザーを返す() throws Exception {
        when(authService.findMe(ME)).thenReturn(Optional.of(YAMADA));

        mockMvc.perform(get("/api/me").with(me()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("yamada"));
    }

    @Test
    void A4_ログインしていない_ユーザーが消されていたら401() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());

        when(authService.findMe(ME)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/me").with(me())).andExpect(status().isUnauthorized());
    }

    @Test
    void A15_プロフィールを返す() throws Exception {
        when(userService.profile(ME, "sato")).thenReturn(new UserProfileResponse("sato", "佐藤", null, null, true, false, 2, 3));

        mockMvc.perform(get("/api/users/sato").with(me()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followedByMe").value(true))
                .andExpect(jsonPath("$.followingCount").value(2))
                .andExpect(jsonPath("$.followerCount").value(3));
    }

    @Test
    void A16_ユーザーの投稿は_続きの基準をServiceに渡す() throws Exception {
        mockMvc.perform(get("/api/users/sato/posts?cursor=abc").with(me())).andExpect(status().isOk());

        verify(userService).posts(ME, "sato", "abc");
    }

    @Test
    void A17_変えた項目だけをServiceに渡す() throws Exception {
        when(userService.updateProfile(ME, new UpdateProfileRequest("山田", null))).thenReturn(YAMADA);

        mockMvc.perform(patch("/api/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"山田\"}").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("山田"));
    }

    @Test
    void A17_ルール違反は400で_欄ごとの理由を返す() throws Exception {
        mockMvc.perform(patch("/api/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \" \", \"bio\": \"%s\"}".formatted("あ".repeat(161))).with(me()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("入力に誤りがあります"))
                .andExpect(jsonPath("$.fields.displayName").value("1〜50文字で入力してください"))
                .andExpect(jsonPath("$.fields.bio").value("160文字までで入力してください"));
        verifyNoInteractions(userService);
    }

    @ParameterizedTest
    // NBSP・BOM・全角スペースと NBSP
    @ValueSource(strings = {"\u00A0", "\uFEFF", "\u3000\u00A0"})
    void A17_見た目が空の表示名は400で_変えない(String displayName) throws Exception {
        mockMvc.perform(patch("/api/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"%s\"}".formatted(displayName)).with(me()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.displayName").value("1〜50文字で入力してください"));
        verifyNoInteractions(userService);
    }

    @Test
    void A18_画像をServiceに渡す() throws Exception {
        when(userService.updateAvatar(eq(ME), any())).thenReturn(new MeResponse("yamada", "山田", "https://example.com/a.png", null));

        mockMvc.perform(multipart(HttpMethod.PUT, "/api/me/avatar")
                        .file(new MockMultipartFile("image", "a.png", "image/png", new byte[] {1})).with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value("https://example.com/a.png"));
    }

    @Test
    void A19_A20_フォローと解除は_変えたあとの状態を返す() throws Exception {
        when(followService.follow(ME, "sato")).thenReturn(new FollowResponse(true, 5));
        when(followService.unfollow(ME, "sato")).thenReturn(new FollowResponse(false, 4));

        mockMvc.perform(put("/api/users/sato/follow").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followedByMe").value(true))
                .andExpect(jsonPath("$.followerCount").value(5));
        mockMvc.perform(delete("/api/users/sato/follow").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followedByMe").value(false));
    }

    @Test
    void A21_A22_フォロー中とフォロワーを取り違えない() throws Exception {
        mockMvc.perform(get("/api/users/sato/following").with(me())).andExpect(status().isOk());
        verify(userService).follows(ME, "sato", false, null);

        mockMvc.perform(get("/api/users/sato/followers").with(me())).andExpect(status().isOk());
        verify(userService).follows(ME, "sato", true, null);
    }

    @Test
    void A23_ページ番号を省くと1ページ目を探す() throws Exception {
        when(userService.search(ME, "sa", 1)).thenReturn(new SearchPageResponse(
                List.of(new UserSummaryResponse("sato", "佐藤", null, null, false, false)), 2));

        mockMvc.perform(get("/api/users?q=sa").with(me()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].username").value("sato"))
                .andExpect(jsonPath("$.nextPage").value(2));
    }
}
