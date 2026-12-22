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
 * A18 アイコンの変更（F7-2）と、アイコンを返す API の avatarUrl を、本物の PostgreSQL と偽物の保存先で確かめる
 * （docs/api.md「A18」「6. 画像の扱い」、docs/features/f7-profile.md「4. 入力のルール」「5. 決まりごと」）
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AvatarApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String IMAGE_MESSAGE = "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください";
    private static final String SIGNED = "https://images.example.test/";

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
        myUsername = "avatar_" + SEQ.incrementAndGet();
        me = signup(myUsername);
    }

    @AfterEach
    void resetStorage() {
        storage.reset();
    }

    Browser signup(String username) throws Exception {
        Browser b = new Browser(mockMvc);
        b.get("/api/me");
        MvcResult result = b.post("/api/auth/signup", """
                {"username": "%s", "displayName": "表示名", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return b;
    }

    static byte[] png() {
        return new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};
    }

    static byte[] jpeg() {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    }

    static MockMultipartFile image(String filename, byte[] content) {
        return new MockMultipartFile("image", filename, "application/octet-stream", content);
    }

    MvcResult changeAvatar(MockMultipartFile... files) throws Exception {
        return me.putMultipart("/api/me/avatar", List.of(files));
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    /** DB に保存したアイコンのオブジェクトキー */
    String avatarKey() {
        return jdbc.queryForObject("SELECT avatar_url FROM users WHERE username = ?", String.class, myUsername);
    }

    long myId() {
        return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, myUsername);
    }

    @Test
    void 画像を送ると_S3に保存してキーをDBに持ち_署名付きURLを返す() throws Exception {
        MvcResult result = changeAvatar(image("me.jpg", jpeg()));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String key = avatarKey();
        // avatars/{ユーザーID}/{ランダムな文字列}.{拡張子}
        assertThat(key).matches("avatars/" + myId() + "/[0-9a-f-]{36}\\.jpg");
        assertThat(storage.get(key)).isEqualTo(jpeg());
        assertThat(storage.contentType(key)).isEqualTo("image/jpeg");
        assertThat(json(result, "$.username")).isEqualTo(myUsername);
        assertThat(json(result, "$.avatarUrl")).isEqualTo(SIGNED + key + "?signed");
        // A4 でも同じアイコンを返す
        assertThat(json(me.get("/api/me"), "$.avatarUrl")).isEqualTo(SIGNED + key + "?signed");
    }

    @Test
    void アイコンを変えると_古い画像をS3から消す() throws Exception {
        changeAvatar(image("first.png", png()));
        String first = avatarKey();

        MvcResult result = changeAvatar(image("second.jpg", jpeg()));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String second = avatarKey();
        assertThat(second).isNotEqualTo(first).endsWith(".jpg");
        assertThat(storage.has(first)).isFalse();
        assertThat(storage.has(second)).isTrue();
    }

    @Test
    void 未設定ならavatarUrlはnull() throws Exception {
        assertThat(json(me.get("/api/me"), "$.avatarUrl")).isNull();
        assertThat(avatarKey()).isNull();
    }

    @Test
    void 過去の投稿_コメント_プロフィール_フォロー一覧_検索にも新しいアイコンを返す() throws Exception {
        Browser other = signup("avatar_other_" + SEQ.incrementAndGet());
        MvcResult posted = me.postMultipart("/api/posts", Map.of("body", "アイコンを変える前の投稿"));
        long postId = ((Number) json(posted, "$.id")).longValue();
        me.post("/api/posts/" + postId + "/comments", "{\"body\": \"変える前のコメント\"}");
        other.put("/api/users/" + myUsername + "/follow");

        changeAvatar(image("me.png", png()));
        String url = SIGNED + avatarKey() + "?signed";

        assertThat(json(other.get("/api/posts/" + postId), "$.author.avatarUrl")).isEqualTo(url);
        assertThat((List<String>) json(other.get("/api/posts?tab=all"), "$.items[?(@.id == %d)].author.avatarUrl".formatted(postId)))
                .containsExactly(url);
        assertThat((List<String>) json(other.get("/api/posts/" + postId + "/comments"), "$.items[*].author.avatarUrl"))
                .containsExactly(url);
        assertThat(json(other.get("/api/users/" + myUsername), "$.avatarUrl")).isEqualTo(url);
        assertThat((List<String>) json(other.get("/api/users/" + myUsername + "/posts"), "$.items[*].author.avatarUrl"))
                .containsExactly(url);
        String otherName = JsonPath.read(other.get("/api/me").getResponse().getContentAsString(), "$.username");
        assertThat((List<String>) json(other.get("/api/users/" + otherName + "/following"), "$.items[*].avatarUrl"))
                .containsExactly(url);
        assertThat((List<String>) json(other.get("/api/users?q=" + myUsername), "$.items[?(@.username == '%s')].avatarUrl".formatted(myUsername)))
                .containsExactly(url);
    }

    @Test
    void 決めた形式以外のファイルは400で_アイコンは変わらない() throws Exception {
        changeAvatar(image("first.png", png()));
        String before = avatarKey();

        MvcResult result = changeAvatar(image("fake.png", "画像ではない".getBytes(StandardCharsets.UTF_8)));

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(result, "$.error")).isEqualTo(IMAGE_MESSAGE);
        assertThat(avatarKey()).isEqualTo(before);
        assertThat(storage.has(before)).isTrue();
    }

    @Test
    void 大きさが5MBを超える画像は413で_アイコンは変わらない() throws Exception {
        MvcResult result = changeAvatar(image("big.png", Arrays.copyOf(png(), 5 * 1024 * 1024 + 1)));

        assertThat(result.getResponse().getStatus()).isEqualTo(413);
        assertThat(json(result, "$.error")).isEqualTo(IMAGE_MESSAGE);
        assertThat(avatarKey()).isNull();
    }

    @Test
    void 画像を送らなければ400() throws Exception {
        MvcResult result = changeAvatar();

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(result, "$.error")).isEqualTo(IMAGE_MESSAGE);
    }

    @Test
    void S3への保存に失敗したら_アイコンは変わらず_古い画像も残す() throws Exception {
        changeAvatar(image("first.png", png()));
        String before = avatarKey();
        storage.failOnPut(1);

        MvcResult result = changeAvatar(image("second.png", png()));

        assertThat(result.getResponse().getStatus()).isEqualTo(500);
        assertThat(avatarKey()).isEqualTo(before);
        assertThat(storage.has(before)).isTrue();
    }

    @Test
    void 古い画像を消せなくても_アイコンの変更は取り消さない() throws Exception {
        changeAvatar(image("first.png", png()));
        storage.failOnDelete(true);

        MvcResult result = changeAvatar(image("second.jpg", jpeg()));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(avatarKey()).endsWith(".jpg");
    }

    @Test
    void ログインしていなければ401() throws Exception {
        Browser guest = new Browser(mockMvc);
        guest.get("/api/me");

        MvcResult result = guest.putMultipart("/api/me/avatar", List.of(image("me.png", png())));

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void CSRF対策のトークンがなければ403で_アイコンは変わらない() throws Exception {
        MvcResult result = me.putMultipartWithoutCsrf("/api/me/avatar", List.of(image("me.png", png())));

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(avatarKey()).isNull();
    }
}
