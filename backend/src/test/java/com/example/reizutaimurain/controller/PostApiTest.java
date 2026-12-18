package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * A5 タイムライン・A6 投稿・A7 投稿の取得・A8 編集・A9 削除 を、本物の PostgreSQL（Testcontainers）で確かめる。
 * 要件定義書「12. 受け入れ基準」の T6・T7・T12・T13・T15・T16・T20・T22・T23 のサーバー側と、F2・F3 の機能定義書のルール
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PostApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** ログインしたユーザー（テストごとに新しく登録する） */
    Browser me;
    String myUsername;

    @BeforeEach
    void login() throws Exception {
        myUsername = newUsername();
        me = signup(myUsername);
    }

    /** ほかのテストクラスのユーザー名と重ならないようにする */
    static String newUsername() {
        return "post_" + SEQ.incrementAndGet();
    }

    /** 新しいユーザーを登録して、ログインしたブラウザを返す */
    Browser signup(String username) throws Exception {
        Browser b = new Browser(mockMvc);
        b.get("/api/me");
        MvcResult result = b.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名 %s", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username, username));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return b;
    }

    long userId(String username) {
        return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
    }

    MvcResult post(Browser b, String body) throws Exception {
        return b.postMultipart("/api/posts", Map.of("body", body));
    }

    /** 投稿して id を返す */
    long postOk(Browser b, String body) throws Exception {
        MvcResult result = post(b, body);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return ((Number) json(result, "$.id")).longValue();
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    /** 一覧の投稿の id を、返ってきた順に */
    static List<Long> ids(MvcResult result) throws Exception {
        List<Number> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(Number::longValue).toList();
    }

    @Nested
    class 投稿する {

        @Test
        void 本文を送ると201で_作った投稿を返す_T20インプレッション数とリツイートは返さない() throws Exception {
            MvcResult result = post(me, "今日はいい天気！\n散歩に行く");

            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            assertThat(json(result, "$.author.username")).isEqualTo(myUsername);
            assertThat(json(result, "$.author.displayName")).isEqualTo("表示名 " + myUsername);
            assertThat(json(result, "$.author.avatarUrl")).isNull();
            assertThat(json(result, "$.body")).isEqualTo("今日はいい天気！\n散歩に行く");
            assertThat((List<?>) json(result, "$.images")).isEmpty();
            assertThat(json(result, "$.commentCount")).isEqualTo(0);
            assertThat(json(result, "$.likeCount")).isEqualTo(0);
            assertThat(json(result, "$.likedByMe")).isEqualTo(false);
            assertThat(json(result, "$.mine")).isEqualTo(true);
            assertThat((String) json(result, "$.createdAt")).endsWith("Z");
            assertThat(json(result, "$.editedAt")).isNull();
            // インプレッション数・リツイートの数は返さない
            assertThat(result.getResponse().getContentAsString()).doesNotContain("impression", "retweet");
        }

        @Test
        void 本文は入力どおりに保存する() throws Exception {
            long id = postOk(me, "  前後の空白も残す  ");

            assertThat(jdbc.queryForObject("SELECT body FROM posts WHERE id = ?", String.class, id))
                    .isEqualTo("  前後の空白も残す  ");
        }

        @Test
        void 改行はLFにそろえて保存する() throws Exception {
            // multipart/form-data で送ると、ブラウザは改行を \r\n に変える
            MvcResult result = post(me, "1行目\r\n2行目\r3行目\n4行目");
            long id = ((Number) json(result, "$.id")).longValue();

            assertThat(json(result, "$.body")).isEqualTo("1行目\n2行目\n3行目\n4行目");
            assertThat(jdbc.queryForObject("SELECT body FROM posts WHERE id = ?", String.class, id))
                    .isEqualTo("1行目\n2行目\n3行目\n4行目");
        }

        @Test
        void 改行は見た目の1文字と数え_そろえたあとで280文字までなら投稿できる() throws Exception {
            // 「あ\r\n」を140回で、そろえると280文字
            assertThat(post(me, "あ\r\n".repeat(140)).getResponse().getStatus()).isEqualTo(201);
            assertThat(post(me, "あ\r\n".repeat(140) + "あ").getResponse().getStatus()).isEqualTo(400);
        }

        @Test
        void 見た目の1文字で数えて280文字までは投稿できる() throws Exception {
            // 家族の絵文字は見た目は1文字（Java の length では 8）
            assertThat(post(me, "👨‍👩‍👧".repeat(280)).getResponse().getStatus()).isEqualTo(201);
            assertThat(post(me, "あ".repeat(280)).getResponse().getStatus()).isEqualTo(201);
        }

        @Test
        void T7_空_空白と改行だけ_281文字は400() throws Exception {
            // 画面（JavaScript の trim()）と同じく、NBSP・全角スペース・U+FEFF も空白として扱う
            for (String body : List.of("", "   ", " \n\n ", " \r\n\t", "  ", "　", "﻿", "あ".repeat(281))) {
                MvcResult result = post(me, body);
                assertThat(result.getResponse().getStatus()).as(body).isEqualTo(400);
                assertThat(json(result, "$.error")).isEqualTo("1〜280文字で入力してください");
            }
            // 本文の項目がないときも同じ
            MvcResult result = me.postMultipart("/api/posts", Map.of());
            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("1〜280文字で入力してください");
        }

        @Test
        void ログインしていなければ401() throws Exception {
            Browser guest = new Browser(mockMvc);
            guest.get("/api/me");

            MvcResult result = post(guest, "こんにちは");
            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("ログインしてください");
        }

        @Test
        void CSRF対策のトークンがなければ403() throws Exception {
            MvcResult result = me.postMultipartWithoutCsrf("/api/posts", Map.of("body", "こんにちは"));
            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE user_id = ?", Long.class, userId(myUsername)))
                    .isZero();
        }
    }

    @Nested
    class タイムライン {

        @Test
        void T6_すべてタブは全ユーザーの投稿を新しい順に返す() throws Exception {
            String otherName = newUsername();
            Browser other = signup(otherName);
            long first = postOk(me, "1つ目");
            long second = postOk(other, "2つ目（他人）");
            long third = postOk(me, "3つ目");

            MvcResult result = me.get("/api/posts?tab=all");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(ids(result)).startsWith(third, second, first);
            assertThat(json(result, "$.items[1].author.username")).isEqualTo(otherName);
            assertThat(json(result, "$.items[1].mine")).isEqualTo(false);
            assertThat(json(result, "$.items[0].mine")).isEqualTo(true);
        }

        @Test
        void tabを省くとすべてタブ() throws Exception {
            long id = postOk(me, "こんにちは");

            assertThat(ids(me.get("/api/posts"))).startsWith(id);
        }

        @Test
        void T15_T16_フォロー中タブは自分とフォローしている人の投稿だけを返す() throws Exception {
            String followeeName = newUsername();
            String strangerName = newUsername();
            Browser followee = signup(followeeName);
            Browser stranger = signup(strangerName);
            jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", userId(myUsername), userId(followeeName));

            long mine = postOk(me, "自分");
            long followed = postOk(followee, "フォローしている人");
            postOk(stranger, "フォローしていない人");

            assertThat(ids(me.get("/api/posts?tab=following"))).containsExactly(followed, mine);

            // フォローを解除すると出なくなる
            jdbc.update("DELETE FROM follows WHERE follower_id = ?", userId(myUsername));
            assertThat(ids(me.get("/api/posts?tab=following"))).containsExactly(mine);
        }

        @Test
        void フォロー中タブで投稿がなければ空の一覧() throws Exception {
            MvcResult result = me.get("/api/posts?tab=following");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(ids(result)).isEmpty();
            assertThat(json(result, "$.nextCursor")).isNull();
        }

        @Test
        void コメント数_いいね数_いいね済みかを返す() throws Exception {
            String otherName = newUsername();
            signup(otherName);
            long id = postOk(me, "件数を数える");
            long myId = userId(myUsername);
            long otherId = userId(otherName);
            jdbc.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'a'), (?, ?, 'b'), (?, ?, 'c')",
                    id, myId, id, otherId, id, otherId);
            jdbc.update("INSERT INTO likes (post_id, user_id) VALUES (?, ?)", id, otherId);

            MvcResult before = me.get("/api/posts?tab=following");
            assertThat(json(before, "$.items[0].commentCount")).isEqualTo(3);
            assertThat(json(before, "$.items[0].likeCount")).isEqualTo(1);
            assertThat(json(before, "$.items[0].likedByMe")).isEqualTo(false);

            jdbc.update("INSERT INTO likes (post_id, user_id) VALUES (?, ?)", id, myId);
            MvcResult after = me.get("/api/posts?tab=following");
            assertThat(json(after, "$.items[0].likeCount")).isEqualTo(2);
            assertThat(json(after, "$.items[0].likedByMe")).isEqualTo(true);
        }

        @Test
        void 編集した投稿はeditedAtを返す() throws Exception {
            long id = postOk(me, "編集する");
            jdbc.update("UPDATE posts SET edited_at = now() WHERE id = ?", id);

            assertThat((String) json(me.get("/api/posts?tab=following"), "$.items[0].editedAt")).endsWith("Z");
        }

        @Test
        void tabがallとfollowing以外なら400() throws Exception {
            MvcResult result = me.get("/api/posts?tab=popular");

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("送られた内容が正しくありません");
        }

        @Test
        void cursorの形が正しくなければ400() throws Exception {
            for (String cursor : List.of("abc", "!!!", "MjAyNg")) {
                MvcResult result = me.get("/api/posts?tab=all&cursor=" + cursor);
                assertThat(result.getResponse().getStatus()).as(cursor).isEqualTo(400);
            }
        }

        @Test
        void ログインしていなければ401() throws Exception {
            Browser guest = new Browser(mockMvc);
            assertThat(guest.get("/api/posts").getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Nested
    class 投稿の詳細 {

        @Test
        void 投稿を1件返す_他人の投稿はmineがfalse() throws Exception {
            Browser other = signup(newUsername());
            long id = postOk(other, "他人の投稿");

            MvcResult result = me.get("/api/posts/" + id);

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.id")).isEqualTo((int) id);
            assertThat(json(result, "$.body")).isEqualTo("他人の投稿");
            assertThat(json(result, "$.mine")).isEqualTo(false);
            assertThat(json(other.get("/api/posts/" + id), "$.mine")).isEqualTo(true);
        }

        @Test
        void なければ404で_この投稿は削除されました() throws Exception {
            MvcResult result = me.get("/api/posts/999999999");

            assertThat(result.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(result, "$.error")).isEqualTo("この投稿は削除されました");
        }

        @Test
        void idが数字でなければ400() throws Exception {
            assertThat(me.get("/api/posts/abc").getResponse().getStatus()).isEqualTo(400);
        }

        @Test
        void ログインしていなければ401() throws Exception {
            long id = postOk(me, "見せない");
            assertThat(new Browser(mockMvc).get("/api/posts/" + id).getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Nested
    class 投稿の編集 {

        MvcResult edit(Browser b, long id, String body) throws Exception {
            return b.patch("/api/posts/" + id, "{\"body\": \"%s\"}".formatted(body));
        }

        @Test
        void T22_本文を書き換えると_editedAtが付き_並び順は変わらない() throws Exception {
            long older = postOk(me, "前の本文");
            long newer = postOk(me, "あとの投稿");

            MvcResult result = edit(me, older, "新しい本文");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.body")).isEqualTo("新しい本文");
            assertThat((String) json(result, "$.editedAt")).endsWith("Z");
            // タイムラインの並び順（投稿日時）は変わらない
            assertThat(ids(me.get("/api/posts?tab=following"))).containsExactly(newer, older);
            assertThat(json(me.get("/api/posts/" + older), "$.body")).isEqualTo("新しい本文");
        }

        @Test
        void 本文が今と同じなら何も変えず_編集済みにしない() throws Exception {
            long id = postOk(me, "同じ本文");

            MvcResult result = edit(me, id, "同じ本文");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.editedAt")).isNull();
            assertThat(jdbc.queryForObject("SELECT edited_at IS NULL FROM posts WHERE id = ?", Boolean.class, id)).isTrue();
        }

        @Test
        void 改行はLFにそろえて保存し_CRLFだけの違いなら編集済みにしない() throws Exception {
            long id = postOk(me, "1行目\n2行目");

            MvcResult same = edit(me, id, "1行目\\r\\n2行目");
            assertThat(json(same, "$.editedAt")).isNull();

            edit(me, id, "1行目\\r\\n3行目");
            assertThat(jdbc.queryForObject("SELECT body FROM posts WHERE id = ?", String.class, id)).isEqualTo("1行目\n3行目");
        }

        @Test
        void 本文のルール違反は400() throws Exception {
            long id = postOk(me, "元の本文");

            for (String body : List.of("", "  \\n  ", "あ".repeat(281))) {
                MvcResult result = edit(me, id, body);
                assertThat(result.getResponse().getStatus()).as(body).isEqualTo(400);
                assertThat(json(result, "$.error")).isEqualTo("1〜280文字で入力してください");
            }
            assertThat(me.patch("/api/posts/" + id, "{}").getResponse().getStatus()).isEqualTo(400);
            assertThat(json(me.get("/api/posts/" + id), "$.body")).isEqualTo("元の本文");
        }

        @Test
        void 画像を送ってきたら400() throws Exception {
            long id = postOk(me, "元の本文");

            MvcResult result = me.patch("/api/posts/" + id, "{\"body\": \"新しい本文\", \"images\": []}");

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(me.get("/api/posts/" + id), "$.body")).isEqualTo("元の本文");
        }

        @Test
        void T23_他人の投稿は403で_書き換わらない() throws Exception {
            Browser other = signup(newUsername());
            long id = postOk(other, "他人の投稿");

            MvcResult result = edit(me, id, "乗っ取り");

            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(json(result, "$.error")).isEqualTo("権限がありません");
            assertThat(json(me.get("/api/posts/" + id), "$.body")).isEqualTo("他人の投稿");
        }

        @Test
        void なければ404() throws Exception {
            MvcResult result = edit(me, 999999999, "新しい本文");

            assertThat(result.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(result, "$.error")).isEqualTo("この投稿は削除されました");
        }
    }

    @Nested
    class 投稿の削除 {

        @Test
        void T12_自分の投稿を削除すると204で_コメントといいねも消える() throws Exception {
            long id = postOk(me, "消す投稿");
            long myId = userId(myUsername);
            jdbc.update("INSERT INTO comments (post_id, user_id, body) VALUES (?, ?, 'コメント')", id, myId);
            jdbc.update("INSERT INTO likes (post_id, user_id) VALUES (?, ?)", id, myId);

            MvcResult result = me.delete("/api/posts/" + id);

            assertThat(result.getResponse().getStatus()).isEqualTo(204);
            assertThat(me.get("/api/posts/" + id).getResponse().getStatus()).isEqualTo(404);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM comments WHERE post_id = ?", Integer.class, id)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM likes WHERE post_id = ?", Integer.class, id)).isZero();
        }

        @Test
        void T13_他人の投稿は403で_消えない() throws Exception {
            Browser other = signup(newUsername());
            long id = postOk(other, "他人の投稿");

            MvcResult result = me.delete("/api/posts/" + id);

            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(me.get("/api/posts/" + id).getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void なければ404() throws Exception {
            assertThat(me.delete("/api/posts/999999999").getResponse().getStatus()).isEqualTo(404);
        }

        @Test
        void CSRF対策のトークンがなければ403で_消えない() throws Exception {
            long id = postOk(me, "消させない");

            assertThat(me.deleteWithoutCsrf("/api/posts/" + id).getResponse().getStatus()).isEqualTo(403);
            assertThat(me.get("/api/posts/" + id).getResponse().getStatus()).isEqualTo(200);
        }
    }

    @Nested
    class 続きの読み込み {

        @Test
        void 二十件ずつ返し_nextCursorで続きを読める() throws Exception {
            List<Long> posted = new ArrayList<>();
            for (int i = 1; i <= 25; i++) {
                posted.add(postOk(me, "投稿 " + i));
            }
            List<Long> newestFirst = posted.reversed();

            MvcResult page1 = me.get("/api/posts?tab=following");
            assertThat(ids(page1)).containsExactlyElementsOf(newestFirst.subList(0, 20));
            String cursor = (String) json(page1, "$.nextCursor");
            assertThat(cursor).isNotBlank();

            // 読み込みの間に新しい投稿が増えても、同じ投稿が2回出たり抜けたりしない
            postOk(me, "あとから増えた投稿");

            MvcResult page2 = me.get("/api/posts?tab=following&cursor=" + cursor);
            assertThat(ids(page2)).containsExactlyElementsOf(newestFirst.subList(20, 25));
            assertThat(json(page2, "$.nextCursor")).isNull();
        }

        @Test
        void ちょうど二十件なら続きはない() throws Exception {
            for (int i = 1; i <= 20; i++) {
                postOk(me, "投稿 " + i);
            }

            MvcResult page = me.get("/api/posts?tab=following");
            assertThat(ids(page)).hasSize(20);
            assertThat(json(page, "$.nextCursor")).isNull();
        }

        @Test
        void 同じ日時の投稿はidの大きい順で_境目でも抜けない() throws Exception {
            long myId = userId(myUsername);
            for (int i = 1; i <= 21; i++) {
                jdbc.update("INSERT INTO posts (user_id, body, created_at) VALUES (?, ?, '2026-12-01T00:00:00Z')", myId, "同時 " + i);
            }
            List<Long> expected = jdbc.queryForList(
                    "SELECT id FROM posts WHERE user_id = ? ORDER BY id DESC", Long.class, myId);

            MvcResult page1 = me.get("/api/posts?tab=following");
            MvcResult page2 = me.get("/api/posts?tab=following&cursor=" + json(page1, "$.nextCursor"));

            List<Long> all = new ArrayList<>(ids(page1));
            all.addAll(ids(page2));
            assertThat(all).containsExactlyElementsOf(expected);
        }
    }
}
