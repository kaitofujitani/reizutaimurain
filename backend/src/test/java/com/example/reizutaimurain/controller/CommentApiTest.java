package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * A10 コメントの一覧・A11 コメントする・A12 コメントを削除する を、本物の PostgreSQL（Testcontainers）で確かめる。
 * 要件定義書「12. 受け入れ基準」の T11・T13 のサーバー側と、docs/features/f5-comment.md のルール
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CommentApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** 投稿する人（A）とコメントする人（B） */
    Browser a;
    Browser b;
    String bUsername;
    long postId;

    @BeforeEach
    void setUp() throws Exception {
        a = signup(newUsername());
        bUsername = newUsername();
        b = signup(bUsername);
        MvcResult posted = a.postMultipart("/api/posts", Map.of("body", "コメントされる投稿"));
        postId = ((Number) json(posted, "$.id")).longValue();
    }

    static String newUsername() {
        return "comment_" + SEQ.incrementAndGet();
    }

    Browser signup(String username) throws Exception {
        Browser browser = new Browser(mockMvc);
        browser.get("/api/me");
        MvcResult result = browser.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名 %s", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username, username));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return browser;
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    String commentsUrl() {
        return "/api/posts/" + postId + "/comments";
    }

    MvcResult comment(Browser browser, String body) throws Exception {
        return browser.post(commentsUrl(), "{\"body\": \"%s\"}".formatted(body));
    }

    long commentOk(Browser browser, String body) throws Exception {
        MvcResult result = comment(browser, body);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return ((Number) json(result, "$.id")).longValue();
    }

    static List<Long> ids(MvcResult result) throws Exception {
        List<Number> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    @Test
    void T11_コメントすると201で作ったコメントを返し_投稿のコメント数が1増える() throws Exception {
        MvcResult result = comment(b, "いいですね！\\n2行目");

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        assertThat(json(result, "$.postId")).isEqualTo((int) postId);
        assertThat(json(result, "$.author.username")).isEqualTo(bUsername);
        assertThat(json(result, "$.author.displayName")).isEqualTo("表示名 " + bUsername);
        assertThat(json(result, "$.body")).isEqualTo("いいですね！\n2行目");
        assertThat(json(result, "$.mine")).isEqualTo(true);
        assertThat((String) json(result, "$.createdAt")).endsWith("Z");
        assertThat(json(a.get("/api/posts/" + postId), "$.commentCount")).isEqualTo(1);
    }

    @Test
    void 一覧は古い順で_自分のコメントだけmineがtrue() throws Exception {
        long first = commentOk(b, "1つ目");
        long second = commentOk(a, "2つ目");

        MvcResult result = b.get(commentsUrl());

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(ids(result)).containsExactly(first, second);
        assertThat(JsonPath.<List<Boolean>>read(result.getResponse().getContentAsString(), "$.items[*].mine"))
                .containsExactly(true, false);
        assertThat(json(result, "$.nextCursor")).isNull();
    }

    @Test
    void 二十件ずつ返し_nextCursorで続きを読める() throws Exception {
        List<Long> posted = new ArrayList<>();
        for (int i = 1; i <= 23; i++) {
            posted.add(commentOk(b, "コメント " + i));
        }

        MvcResult page1 = b.get(commentsUrl());
        assertThat(ids(page1)).containsExactlyElementsOf(posted.subList(0, 20));
        MvcResult page2 = b.get(commentsUrl() + "?cursor=" + json(page1, "$.nextCursor"));
        assertThat(ids(page2)).containsExactlyElementsOf(posted.subList(20, 23));
        assertThat(json(page2, "$.nextCursor")).isNull();
    }

    @Test
    void 本文のルール違反は400() throws Exception {
        for (String body : List.of("", " \\n ", "あ".repeat(281))) {
            MvcResult result = comment(b, body);
            assertThat(result.getResponse().getStatus()).as(body).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("1〜280文字で入力してください");
        }
        assertThat(b.post(commentsUrl(), "{}").getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void 投稿がなければ一覧もコメントも404() throws Exception {
        assertThat(b.get("/api/posts/999999999/comments").getResponse().getStatus()).isEqualTo(404);
        MvcResult result = b.post("/api/posts/999999999/comments", "{\"body\": \"こんにちは\"}");
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(result, "$.error")).isEqualTo("この投稿は削除されました");
    }

    @Test
    void 自分のコメントを削除すると204で_コメント数が1減る() throws Exception {
        long id = commentOk(b, "消すコメント");

        assertThat(b.delete("/api/comments/" + id).getResponse().getStatus()).isEqualTo(204);
        assertThat(ids(b.get(commentsUrl()))).isEmpty();
        assertThat(json(a.get("/api/posts/" + postId), "$.commentCount")).isEqualTo(0);
    }

    @Test
    void T13_他人のコメントは_自分の投稿についたものでも403で消えない() throws Exception {
        long id = commentOk(b, "B のコメント");

        MvcResult result = a.delete("/api/comments/" + id);

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(result, "$.error")).isEqualTo("権限がありません");
        assertThat(ids(a.get(commentsUrl()))).containsExactly(id);
    }

    @Test
    void ないコメントの削除は404() throws Exception {
        assertThat(b.delete("/api/comments/999999999").getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void 投稿を削除するとコメントも消える() throws Exception {
        long id = commentOk(b, "投稿と一緒に消える");

        a.delete("/api/posts/" + postId);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comments WHERE id = ?", Integer.class, id)).isZero();
    }

    @Test
    void ログインしていなければ401_CSRF対策のトークンがなければ403() throws Exception {
        Browser guest = new Browser(mockMvc);
        assertThat(guest.get(commentsUrl()).getResponse().getStatus()).isEqualTo(401);

        long id = commentOk(b, "消させない");
        assertThat(b.postWithoutCsrf(commentsUrl(), "{\"body\": \"a\"}").getResponse().getStatus()).isEqualTo(403);
        assertThat(b.deleteWithoutCsrf("/api/comments/" + id).getResponse().getStatus()).isEqualTo(403);
    }
}
