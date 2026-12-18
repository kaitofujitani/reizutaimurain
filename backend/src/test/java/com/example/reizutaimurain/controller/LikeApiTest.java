package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * A13 いいねする・A14 いいねを取り消す を、本物の PostgreSQL（Testcontainers）で確かめる。
 * 要件定義書「12. 受け入れ基準」の T10 のサーバー側と、docs/features/f6-like.md のルール
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class LikeApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    /** 投稿する人（A）といいねする人（B） */
    Browser a;
    Browser b;
    long postId;

    @BeforeEach
    void setUp() throws Exception {
        a = signup();
        b = signup();
        MvcResult posted = a.postMultipart("/api/posts", Map.of("body", "いいねされる投稿"));
        postId = ((Number) json(posted, "$.id")).longValue();
    }

    Browser signup() throws Exception {
        String username = "like_" + SEQ.incrementAndGet();
        Browser browser = new Browser(mockMvc);
        browser.get("/api/me");
        MvcResult result = browser.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return browser;
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    String url() {
        return "/api/posts/" + postId + "/like";
    }

    @Test
    void T10_いいねすると数が1増えていいね済みになり_取り消すと1減る() throws Exception {
        MvcResult liked = b.put(url());
        assertThat(liked.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(liked, "$.likeCount")).isEqualTo(1);
        assertThat(json(liked, "$.likedByMe")).isEqualTo(true);

        // ほかの画面（投稿の取得・タイムライン）でも同じ状態が出る
        MvcResult post = b.get("/api/posts/" + postId);
        assertThat(json(post, "$.likeCount")).isEqualTo(1);
        assertThat(json(post, "$.likedByMe")).isEqualTo(true);
        assertThat(json(a.get("/api/posts/" + postId), "$.likedByMe")).isEqualTo(false);

        MvcResult unliked = b.delete(url());
        assertThat(unliked.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(unliked, "$.likeCount")).isEqualTo(0);
        assertThat(json(unliked, "$.likedByMe")).isEqualTo(false);
    }

    @Test
    void 自分の投稿にもいいねできる() throws Exception {
        MvcResult liked = a.put(url());

        assertThat(json(liked, "$.likeCount")).isEqualTo(1);
        assertThat(json(liked, "$.likedByMe")).isEqualTo(true);
    }

    @Test
    void 何度いいねしても1回分で_いいねしていないのに取り消してもエラーにしない() throws Exception {
        b.put(url());
        MvcResult again = b.put(url());
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(again, "$.likeCount")).isEqualTo(1);

        b.delete(url());
        MvcResult againDelete = b.delete(url());
        assertThat(againDelete.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(againDelete, "$.likeCount")).isEqualTo(0);
        assertThat(json(againDelete, "$.likedByMe")).isEqualTo(false);
    }

    @Test
    void 数はいいねした人の合計() throws Exception {
        a.put(url());
        MvcResult result = b.put(url());

        assertThat(json(result, "$.likeCount")).isEqualTo(2);
    }

    @Test
    void 投稿がなければ404() throws Exception {
        for (MvcResult result : new MvcResult[] {b.put("/api/posts/999999999/like"), b.delete("/api/posts/999999999/like")}) {
            assertThat(result.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(result, "$.error")).isEqualTo("この投稿は削除されました");
        }
    }

    @Test
    void ログインしていなければ401() throws Exception {
        Browser guest = new Browser(mockMvc);
        guest.get("/api/me");
        assertThat(guest.put(url()).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void CSRF対策のトークンがなければ403() throws Exception {
        b.put(url());
        assertThat(b.deleteWithoutCsrf(url()).getResponse().getStatus()).isEqualTo(403);
        assertThat(json(b.get("/api/posts/" + postId), "$.likedByMe")).isEqualTo(true);
    }
}
