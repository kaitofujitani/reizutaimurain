package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.FakeImageStorage;
import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 投稿の画像（F4）を、本物の PostgreSQL（Testcontainers）と偽物の保存先（FakeImageStorage）で確かめる。
 * 要件定義書「12. 受け入れ基準」の T8・T9 のサーバー側と、docs/api.md の A6・A9・「6. 画像の扱い」
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PostImageApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String IMAGE_MESSAGE = "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FakeImageStorage storage;

    Browser me;
    String myUsername;

    @BeforeEach
    void login() throws Exception {
        storage.reset();
        myUsername = "img_" + SEQ.incrementAndGet();
        me = new Browser(mockMvc);
        me.get("/api/me");
        MvcResult result = me.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名", "email": "%s@example.com", "password": "password123"}
                """.formatted(myUsername, myUsername));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }

    @AfterEach
    void resetStorage() {
        storage.reset();
    }

    // 各形式の先頭のバイト（ファイルの中身で形式を決める）
    static byte[] png() {
        return new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};
    }

    static byte[] jpeg() {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    }

    static byte[] gif() {
        return "GIF89a...".getBytes(StandardCharsets.US_ASCII);
    }

    static byte[] webp() {
        return "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);
    }

    static MockMultipartFile image(String filename, byte[] content) {
        return new MockMultipartFile("images", filename, "application/octet-stream", content);
    }

    /** 大きさが size バイトの PNG（先頭だけ PNG の形にして、残りは 0 で埋める） */
    static byte[] pngOfSize(int size) {
        return Arrays.copyOf(png(), size);
    }

    MvcResult post(String body, MockMultipartFile... files) throws Exception {
        return me.postMultipart("/api/posts", Map.of("body", body), List.of(files));
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    long postCount() {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM posts p JOIN users u ON u.id = p.user_id WHERE u.username = ?", Long.class, myUsername);
    }

    @Nested
    class 画像を付けて投稿する {

        @Test
        void T8_4枚付けると_選んだ順に保存し_署名付きURLを返す() throws Exception {
            MvcResult result = post("4枚の画像",
                    image("a.png", png()), image("b.jpg", jpeg()), image("c.gif", gif()), image("d.webp", webp()));

            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            long id = ((Number) json(result, "$.id")).longValue();
            assertThat((List<Integer>) json(result, "$.images[*].position")).containsExactly(1, 2, 3, 4);
            assertThat((List<String>) json(result, "$.images[*].url")).containsExactly(
                    "https://images.example.test/posts/%d/1.png?signed".formatted(id),
                    "https://images.example.test/posts/%d/2.jpg?signed".formatted(id),
                    "https://images.example.test/posts/%d/3.gif?signed".formatted(id),
                    "https://images.example.test/posts/%d/4.webp?signed".formatted(id));
            // S3 には中身と形式を、DB にはオブジェクトキーだけを保存する
            assertThat(storage.get("posts/%d/1.png".formatted(id))).isEqualTo(png());
            assertThat(storage.contentType("posts/%d/1.png".formatted(id))).isEqualTo("image/png");
            assertThat(storage.contentType("posts/%d/2.jpg".formatted(id))).isEqualTo("image/jpeg");
            assertThat(storage.contentType("posts/%d/3.gif".formatted(id))).isEqualTo("image/gif");
            assertThat(storage.contentType("posts/%d/4.webp".formatted(id))).isEqualTo("image/webp");
            assertThat(jdbc.queryForList("SELECT image_url FROM post_images WHERE post_id = ? ORDER BY position", String.class, id))
                    .containsExactly("posts/%d/1.png".formatted(id), "posts/%d/2.jpg".formatted(id),
                            "posts/%d/3.gif".formatted(id), "posts/%d/4.webp".formatted(id));
        }

        @Test
        void 拡張子は信用せず_中身の形式で保存する() throws Exception {
            MvcResult result = post("拡張子が違う", image("photo.gif", png()));

            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            long id = ((Number) json(result, "$.id")).longValue();
            assertThat(storage.contentType("posts/%d/1.png".formatted(id))).isEqualTo("image/png");
        }

        @Test
        void 画像を5枚送ると400で_何も保存しない() throws Exception {
            MvcResult result = post("5枚",
                    image("1.png", png()), image("2.png", png()), image("3.png", png()), image("4.png", png()), image("5.png", png()));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("画像は4枚までです");
            assertThat(postCount()).isZero();
        }

        @Test
        void T9_決めた形式以外のファイルは400で_何も保存しない() throws Exception {
            MvcResult result = post("形式違い", image("1.png", png()), image("fake.png", "これは画像ではない".getBytes(StandardCharsets.UTF_8)));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo(IMAGE_MESSAGE);
            assertThat(postCount()).isZero();
        }

        @Test
        void 空のファイルは400() throws Exception {
            MvcResult result = post("空", image("empty.png", new byte[0]));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo(IMAGE_MESSAGE);
        }

        @Test
        void T9_5MBを超える画像は413で_5MBちょうどは付けられる() throws Exception {
            MvcResult tooLarge = post("大きすぎる", image("big.png", pngOfSize(5 * 1024 * 1024 + 1)));
            assertThat(tooLarge.getResponse().getStatus()).isEqualTo(413);
            assertThat(json(tooLarge, "$.error")).isEqualTo(IMAGE_MESSAGE);
            assertThat(postCount()).isZero();

            MvcResult justFits = post("ちょうど5MB", image("max.png", pngOfSize(5 * 1024 * 1024)));
            assertThat(justFits.getResponse().getStatus()).isEqualTo(201);
        }

        @Test
        void 本文が空なら_画像があっても400で何も保存しない() throws Exception {
            MvcResult result = post(" ", image("a.png", png()));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("1〜280文字で入力してください");
            assertThat(postCount()).isZero();
        }

        @Test
        void S3への保存が途中で失敗したら_投稿を保存せず_保存済みの画像も消す() throws Exception {
            storage.failOnPut(2);

            MvcResult result = post("保存に失敗", image("1.png", png()), image("2.png", png()));

            assertThat(result.getResponse().getStatus()).isEqualTo(500);
            assertThat(postCount()).isZero();
            // 1枚目は保存できたが、2枚目で失敗したので消している
            assertThat(storage.savedKeys()).hasSize(1);
            assertThat(storage.has(storage.savedKeys().getFirst())).isFalse();
        }

        @Test
        void 画像がなければimagesは空() throws Exception {
            MvcResult result = post("文章だけ");

            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            assertThat((List<?>) json(result, "$.images")).isEmpty();
        }
    }

    @Nested
    class 画像を表示する {

        @Test
        void タイムライン_投稿の詳細_ユーザーの投稿の一覧で_画像を選んだ順に返す() throws Exception {
            long withImages = ((Number) json(post("画像あり", image("a.jpg", jpeg()), image("b.png", png())), "$.id")).longValue();
            long withoutImages = ((Number) json(post("画像なし"), "$.id")).longValue();

            List<String> expected = List.of(
                    "https://images.example.test/posts/%d/1.jpg?signed".formatted(withImages),
                    "https://images.example.test/posts/%d/2.png?signed".formatted(withImages));

            MvcResult timeline = me.get("/api/posts?tab=all");
            assertThat((List<String>) json(timeline, "$.items[?(@.id == %d)].images[*].url".formatted(withImages)))
                    .containsExactlyElementsOf(expected);
            assertThat((List<?>) json(timeline, "$.items[?(@.id == %d)].images[*]".formatted(withoutImages))).isEmpty();

            MvcResult detail = me.get("/api/posts/" + withImages);
            assertThat((List<String>) json(detail, "$.images[*].url")).containsExactlyElementsOf(expected);
            assertThat((List<Integer>) json(detail, "$.images[*].position")).containsExactly(1, 2);

            MvcResult byAuthor = me.get("/api/users/" + myUsername + "/posts");
            assertThat((List<String>) json(byAuthor, "$.items[?(@.id == %d)].images[*].url".formatted(withImages)))
                    .containsExactlyElementsOf(expected);
        }

        @Test
        void 本文を編集しても画像はそのまま() throws Exception {
            long id = ((Number) json(post("編集前", image("a.png", png())), "$.id")).longValue();

            MvcResult result = me.patch("/api/posts/" + id, "{\"body\": \"編集後\"}");

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat((List<String>) json(result, "$.images[*].url"))
                    .containsExactly("https://images.example.test/posts/%d/1.png?signed".formatted(id));
        }
    }

    @Nested
    class 投稿を削除する {

        @Test
        void 投稿を消すと_S3の画像も消す() throws Exception {
            long id = ((Number) json(post("消す", image("a.png", png()), image("b.png", png())), "$.id")).longValue();
            assertThat(storage.has("posts/%d/1.png".formatted(id))).isTrue();

            MvcResult result = me.delete("/api/posts/" + id);

            assertThat(result.getResponse().getStatus()).isEqualTo(204);
            assertThat(storage.has("posts/%d/1.png".formatted(id))).isFalse();
            assertThat(storage.has("posts/%d/2.png".formatted(id))).isFalse();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM post_images WHERE post_id = ?", Long.class, id)).isZero();
        }

        @Test
        void S3の画像を消せなくても_投稿の削除は取り消さない() throws Exception {
            long id = ((Number) json(post("消す", image("a.png", png())), "$.id")).longValue();
            storage.failOnDelete(true);

            MvcResult result = me.delete("/api/posts/" + id);

            assertThat(result.getResponse().getStatus()).isEqualTo(204);
            assertThat(me.get("/api/posts/" + id).getResponse().getStatus()).isEqualTo(404);
        }
    }
}
