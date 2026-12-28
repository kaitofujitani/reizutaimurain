package com.example.reizutaimurain.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.reizutaimurain.dto.CommentResponse;
import com.example.reizutaimurain.dto.LikeResponse;
import com.example.reizutaimurain.dto.PageResponse;
import com.example.reizutaimurain.dto.PostResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** コメント（A10〜A12）といいね（A13・A14）の単体テスト */
class CommentLikeControllerTest extends ControllerUnitTest {

    private static final CommentResponse COMMENT = new CommentResponse(
            100, 10, new PostResponse.Author("yamada", "山田", null), "コメント", true, Instant.parse("2026-12-28T00:00:00Z"));

    @Test
    void A10_投稿のコメントの一覧を返す() throws Exception {
        when(commentService.list(ME, 10, "abc")).thenReturn(new PageResponse<>(List.of(COMMENT), null));

        mockMvc.perform(get("/api/posts/10/comments?cursor=abc").with(me()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].body").value("コメント"))
                .andExpect(jsonPath("$.items[0].mine").value(true));
    }

    @Test
    void A11_コメントすると201() throws Exception {
        when(commentService.create(ME, 10, "コメント")).thenReturn(COMMENT);

        mockMvc.perform(post("/api/posts/10/comments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"コメント\"}").with(me()).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100));
    }

    @Test
    void A12_コメントを削除すると204() throws Exception {
        mockMvc.perform(delete("/api/comments/100").with(me()).with(csrf())).andExpect(status().isNoContent());

        verify(commentService).delete(ME, 100);
    }

    @Test
    void A13_いいねすると_変えたあとの数と状態を返す() throws Exception {
        when(likeService.like(ME, 10)).thenReturn(new LikeResponse(4, true));

        mockMvc.perform(put("/api/posts/10/like").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(4))
                .andExpect(jsonPath("$.likedByMe").value(true));
    }

    @Test
    void A14_いいねを取り消すと_変えたあとの数と状態を返す() throws Exception {
        when(likeService.unlike(ME, 10)).thenReturn(new LikeResponse(3, false));

        mockMvc.perform(delete("/api/posts/10/like").with(me()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(3))
                .andExpect(jsonPath("$.likedByMe").value(false));
    }
}
