package com.example.reizutaimurain.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import com.example.reizutaimurain.service.ForbiddenException;
import com.example.reizutaimurain.service.InvalidInputException;
import com.example.reizutaimurain.service.NotFoundException;
import com.example.reizutaimurain.service.PayloadTooLargeException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

/** A5〜A9（docs/api.md）の単体テスト */
class PostControllerTest extends ControllerUnitTest {

    private static final PostResponse POST = new PostResponse(
            10, new PostResponse.Author("yamada", "山田", null), "本文", List.of(), 2, 3, true, true,
            Instant.parse("2026-12-28T00:00:00Z"), null);

    @Test
    void A5_タブを省くとすべてのタブとして読み_一覧をJSONで返す() throws Exception {
        when(postService.timeline(ME, "all", null)).thenReturn(new PageResponse<>(List.of(POST), "next"));

        mockMvc.perform(get("/api/posts").with(me()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(10))
                .andExpect(jsonPath("$.items[0].author.username").value("yamada"))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-12-28T00:00:00Z"))
                .andExpect(jsonPath("$.nextCursor").value("next"));
    }

    @Test
    void A5_タブと続きの基準をServiceに渡す() throws Exception {
        mockMvc.perform(get("/api/posts?tab=following&cursor=abc").with(me())).andExpect(status().isOk());

        verify(postService).timeline(ME, "following", "abc");
    }

    @Test
    void A6_本文と画像を選んだ順に渡し_201を返す() throws Exception {
        when(postService.create(eq(ME), eq("本文"), any())).thenReturn(POST);

        mockMvc.perform(multipart("/api/posts")
                        .file(new MockMultipartFile("images", "a.png", "image/png", new byte[] {1}))
                        .file(new MockMultipartFile("images", "b.png", "image/png", new byte[] {2}))
                        .param("body", "本文").with(me()).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("本文"));

        verify(postService).create(eq(ME), eq("本文"), argThat(files -> files.size() == 2
                && files.get(0).getOriginalFilename().equals("a.png")
                && files.get(1).getOriginalFilename().equals("b.png")));
    }

    @Test
    void A6_画像がなければ空の一覧を渡す() throws Exception {
        mockMvc.perform(multipart("/api/posts").param("body", "本文").with(me()).with(csrf()))
                .andExpect(status().isCreated());

        verify(postService).create(ME, "本文", List.of());
    }

    @Test
    void A6_入力のルール違反は400_画像が大きすぎれば413() throws Exception {
        when(postService.create(anyLong(), any(), any()))
                .thenThrow(new InvalidInputException("1〜280文字で入力してください"))
                .thenThrow(new PayloadTooLargeException("大きすぎます"));

        mockMvc.perform(multipart("/api/posts").with(me()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("1〜280文字で入力してください"))
                // 欄ごとの理由がないときは、項目ごと省く
                .andExpect(jsonPath("$.fields").doesNotExist());
        mockMvc.perform(multipart("/api/posts").with(me()).with(csrf())).andExpect(status().isContentTooLarge());
    }

    @Test
    void A7_なければ404で_Serviceの文言をそのまま返す() throws Exception {
        when(postService.get(ME, 10)).thenThrow(new NotFoundException("この投稿は削除されました"));

        mockMvc.perform(get("/api/posts/10").with(me()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("この投稿は削除されました"));
    }

    @Test
    void A7_idが数字でなければ400() throws Exception {
        mockMvc.perform(get("/api/posts/abc").with(me())).andExpect(status().isBadRequest());
        verifyNoInteractions(postService);
    }

    @Test
    void A8_本文を渡して_変えたあとの投稿を返す() throws Exception {
        when(postService.update(ME, 10, "新しい本文")).thenReturn(POST);

        mockMvc.perform(patch("/api/posts/10").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"新しい本文\"}").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    void A8_画像を送ってきたら400で_編集しない() throws Exception {
        mockMvc.perform(patch("/api/posts/10").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"本文\", \"images\": []}").with(me()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("編集できるのは本文だけです"));
        verifyNoInteractions(postService);
    }

    @Test
    void A8_JSONの形が正しくなければ400() throws Exception {
        mockMvc.perform(patch("/api/posts/10").contentType(MediaType.APPLICATION_JSON)
                        .content("{").with(me()).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void A9_削除すると204で_中身は返さない() throws Exception {
        mockMvc.perform(delete("/api/posts/10").with(me()).with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(postService).delete(ME, 10);
    }

    @Test
    void A9_他人の投稿は403() throws Exception {
        doThrow(new ForbiddenException()).when(postService).delete(ME, 10);

        mockMvc.perform(delete("/api/posts/10").with(me()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("権限がありません"));
    }

    @Test
    void ログインしていなければ401で_Serviceを呼ばない() throws Exception {
        mockMvc.perform(get("/api/posts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("ログインしてください"));
        verifyNoInteractions(postService);
    }

    @Test
    void CSRF対策のトークンがなければ403で_Serviceを呼ばない() throws Exception {
        mockMvc.perform(delete("/api/posts/10").with(me()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("画面を読み込み直してください"));
        verifyNoInteractions(postService);
    }

    @Test
    void 対応していないメソッドは405() throws Exception {
        mockMvc.perform(put("/api/posts/10").with(me()).with(csrf()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("この操作はできません"));
    }

    @Test
    void 思わぬエラーは500で_中身を画面に出さない() throws Exception {
        when(postService.get(ME, 10)).thenThrow(new IllegalStateException("内部の情報"));

        mockMvc.perform(get("/api/posts/10").with(me()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("サーバーでエラーが起きました"));
    }
}
