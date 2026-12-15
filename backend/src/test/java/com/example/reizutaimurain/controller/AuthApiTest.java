package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.example.reizutaimurain.security.JwtTokenProvider;
import com.example.reizutaimurain.service.TokenService;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
 * A1〜A4・A24（ユーザー登録・ログイン・ログアウト・ログイン中のユーザー・トークンの再発行）を、本物の PostgreSQL（Testcontainers）で確かめる。
 * T1〜T5・T21・T25 は要件定義書「12. 受け入れ基準」のサーバー側
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String PASSWORD = "password123";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtTokenProvider jwtTokenProvider;

    @Autowired
    TokenService tokenService;

    Browser browser;

    @BeforeEach
    void openBrowser() throws Exception {
        browser = new Browser(mockMvc);
        // 画面は起動したときに A4 を呼び、CSRF 対策のトークンを受け取る
        browser.get("/api/me");
    }

    /** 起動して CSRF 対策のトークンを受け取った、別のブラウザ */
    Browser freshBrowser() throws Exception {
        Browser b = new Browser(mockMvc);
        b.get("/api/me");
        return b;
    }

    /** テストごとに重ならないユーザー名 */
    static String newUsername() {
        return "user_" + SEQ.incrementAndGet();
    }

    static String signupJson(String username, String displayName, String email, String password) {
        return """
                {"username": %s, "displayName": %s, "email": %s, "password": %s}
                """.formatted(quote(username), quote(displayName), quote(email), quote(password));
    }

    static String loginJson(String email, String password) {
        return """
                {"email": %s, "password": %s}
                """.formatted(quote(email), quote(password));
    }

    static String quote(String value) {
        return value == null ? "null" : "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    static Object json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    /** 新しいユーザーを登録し、そのメールアドレスを返す */
    String signup(Browser b, String username) throws Exception {
        String email = username + "@example.com";
        MvcResult result = b.post("/api/auth/signup", signupJson(username, "テスト ユーザー", email, PASSWORD));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return email;
    }

    @Nested
    class ログイン中のユーザーの取得 {

        @Test
        void ログインしていなければ401で_CSRF対策のトークンは渡す() throws Exception {
            Browser fresh = new Browser(mockMvc);
            MvcResult result = fresh.get("/api/me");

            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("ログインしてください");
            assertThat(fresh.cookie("XSRF-TOKEN")).isNotBlank();
        }
    }

    @Nested
    class ユーザー登録 {

        @Test
        void T1_新しいユーザー名とメールアドレスで登録するとログインした状態になる() throws Exception {
            String username = newUsername();
            MvcResult result = browser.post("/api/auth/signup",
                    signupJson(username, "  山田 太郎  ", username + "@example.com", PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            assertThat(json(result, "$.username")).isEqualTo(username);
            assertThat(json(result, "$.displayName")).isEqualTo("山田 太郎");
            assertThat(browser.cookie("ACCESS_TOKEN")).isNotBlank();
            assertThat(browser.cookie("REFRESH_TOKEN")).isNotBlank();

            MvcResult me = browser.get("/api/me");
            assertThat(me.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(me, "$.username")).isEqualTo(username);
        }

        @Test
        void パスワードはハッシュ化して保存する() throws Exception {
            String username = newUsername();
            signup(browser, username);

            String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = ?", String.class, username);
            assertThat(hash).isNotEqualTo(PASSWORD).startsWith("$2");
        }

        @Test
        void T2_使われているユーザー名は大文字小文字が違っても登録できない() throws Exception {
            String username = newUsername();
            signup(freshBrowser(), username);
            int before = countUsers();

            MvcResult result = browser.post("/api/auth/signup",
                    signupJson(username.toUpperCase(), "別の人", "other_" + username + "@example.com", PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(409);
            assertThat(json(result, "$.fields.username")).isEqualTo("すでに使われています");
            assertThat(countUsers()).isEqualTo(before);
            assertThat(browser.cookie("ACCESS_TOKEN")).isNull();
        }

        @Test
        void T2_使われているメールアドレスは大文字小文字が違っても登録できない() throws Exception {
            String username = newUsername();
            String email = signup(freshBrowser(), username);

            MvcResult result = browser.post("/api/auth/signup",
                    signupJson(newUsername(), "別の人", email.toUpperCase(), PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(409);
            assertThat(json(result, "$.fields.email")).isEqualTo("すでに使われています");
        }

        @Test
        void 入力のルールに合わなければ400で欄ごとの理由を返す() throws Exception {
            MvcResult result = browser.post("/api/auth/signup", signupJson("ab", "   ", "not-an-email", "short"));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("入力に誤りがあります");
            assertThat(json(result, "$.fields.username")).isEqualTo("3〜15文字の英数字と _ で入力してください");
            assertThat(json(result, "$.fields.displayName")).isEqualTo("1〜50文字で入力してください");
            assertThat(json(result, "$.fields.email")).isEqualTo("メールアドレスの形で入力してください");
            assertThat(json(result, "$.fields.password")).isEqualTo("8文字以上で入力してください");
        }

        @Test
        void 項目がないときも400() throws Exception {
            MvcResult result = browser.post("/api/auth/signup", "{}");

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.fields.username")).isNotNull();
            assertThat(json(result, "$.fields.password")).isNotNull();
        }

        @Test
        void 表示名は見た目の1文字を1文字として数える() throws Exception {
            String family = "👨‍👩‍👧"; // 5つの文字（コードポイント）からできた、見た目の1文字
            String ok = newUsername();
            MvcResult fifty = browser.post("/api/auth/signup",
                    signupJson(ok, family.repeat(50), ok + "@example.com", PASSWORD));
            assertThat(fifty.getResponse().getStatus()).isEqualTo(201);

            Browser other = freshBrowser();
            String ng = newUsername();
            MvcResult fiftyOne = other.post("/api/auth/signup",
                    signupJson(ng, family.repeat(51), ng + "@example.com", PASSWORD));
            assertThat(fiftyOne.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(fiftyOne, "$.fields.displayName")).isEqualTo("1〜50文字で入力してください");
        }

        @Test
        void パスワードは72バイトまで() throws Exception {
            String username = newUsername();
            MvcResult result = browser.post("/api/auth/signup",
                    signupJson(username, "テスト", username + "@example.com", "a".repeat(73)));

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.fields.password")).isEqualTo("長すぎます（半角72文字まで）");
        }

        @Test
        void CSRF対策のトークンがなければ403() throws Exception {
            String username = newUsername();
            MvcResult result = browser.postWithoutCsrf("/api/auth/signup",
                    signupJson(username, "テスト", username + "@example.com", PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(json(result, "$.error")).isEqualTo("画面を読み込み直してください");
        }

        @Test
        void JSONの形が正しくなければ400() throws Exception {
            MvcResult result = browser.post("/api/auth/signup", "{");

            assertThat(result.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(result, "$.error")).isEqualTo("送られた内容が正しくありません");
        }
    }

    @Nested
    class ログイン {

        String username;
        String email;

        @BeforeEach
        void createUser() throws Exception {
            username = newUsername();
            email = signup(freshBrowser(), username);
        }

        @Test
        void T3_正しいメールアドレスとパスワードでログインできる() throws Exception {
            String tokenBefore = browser.cookie("XSRF-TOKEN");
            MvcResult result = browser.post("/api/auth/login", loginJson(email.toUpperCase(), PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(result, "$.username")).isEqualTo(username);
            // ログインしたら CSRF 対策のトークンを作り直す
            assertThat(browser.cookie("XSRF-TOKEN")).isNotBlank().isNotEqualTo(tokenBefore);

            MvcResult me = browser.get("/api/me");
            assertThat(me.getResponse().getStatus()).isEqualTo(200);
            assertThat(json(me, "$.username")).isEqualTo(username);
        }

        @Test
        void T4_パスワードが違えばログインできない() throws Exception {
            MvcResult result = browser.post("/api/auth/login", loginJson(email, "wrong-password"));

            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("メールアドレスまたはパスワードが違います");
            assertThat(browser.cookie("ACCESS_TOKEN")).isNull();
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void T4_登録されていないメールアドレスでも同じエラーを返す() throws Exception {
            MvcResult result = browser.post("/api/auth/login", loginJson("nobody@example.com", PASSWORD));

            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("メールアドレスまたはパスワードが違います");
        }

        @Test
        void 項目がない_長すぎるパスワードも同じエラーを返す() throws Exception {
            assertThat(json(browser.post("/api/auth/login", "{}"), "$.error"))
                    .isEqualTo("メールアドレスまたはパスワードが違います");
            assertThat(json(browser.post("/api/auth/login", loginJson(email, "a".repeat(100))), "$.error"))
                    .isEqualTo("メールアドレスまたはパスワードが違います");
        }

        @Test
        void T25_ブラウザを閉じてCookieが消えるとログアウトした状態になる() throws Exception {
            // Cookie に有効期限が付かないこと（ブラウザを閉じると消えること）は CookieAttributesTest で確かめる
            browser.post("/api/auth/login", loginJson(email, PASSWORD));
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(200);

            browser.closeAndReopen(List.of("ACCESS_TOKEN", "REFRESH_TOKEN", "XSRF-TOKEN"));
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void リフレッシュトークンはハッシュにして保存する() throws Exception {
            browser.post("/api/auth/login", loginJson(email, PASSWORD));
            String refreshToken = browser.cookie("REFRESH_TOKEN");

            List<String> hashes = jdbc.queryForList(
                    "SELECT token_hash FROM refresh_tokens r JOIN users u ON u.id = r.user_id WHERE u.username = ?",
                    String.class, username);
            assertThat(hashes).isNotEmpty().doesNotContain(refreshToken).allMatch(hash -> hash.length() == 64);
        }
    }

    @Nested
    class トークンの再発行 {

        String username;

        @BeforeEach
        void login() throws Exception {
            username = newUsername();
            signup(browser, username);
        }

        @Test
        void 再発行すると2つのトークンが新しくなり_古いリフレッシュトークンは使えない() throws Exception {
            String oldAccess = browser.cookie("ACCESS_TOKEN");
            String oldRefresh = browser.cookie("REFRESH_TOKEN");

            MvcResult result = browser.post("/api/auth/refresh", "");
            assertThat(result.getResponse().getStatus()).isEqualTo(204);
            assertThat(browser.cookie("ACCESS_TOKEN")).isNotBlank().isNotEqualTo(oldAccess);
            assertThat(browser.cookie("REFRESH_TOKEN")).isNotBlank().isNotEqualTo(oldRefresh);
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(200);

            // 使い切ったリフレッシュトークンをもう一度使っても、再発行できない
            Browser attacker = freshBrowser();
            attacker.setCookie("REFRESH_TOKEN", oldRefresh);
            assertThat(attacker.post("/api/auth/refresh", "").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void アクセストークンの期限が切れたら401で_再発行すると使える() throws Exception {
            long userId = userId(username);
            // 6分前に作ったアクセストークン（期限は5分）
            browser.setCookie("ACCESS_TOKEN", jwtTokenProvider.createAccessToken(userId, Instant.now().minus(Duration.ofMinutes(6))));
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(401);

            assertThat(browser.post("/api/auth/refresh", "").getResponse().getStatus()).isEqualTo(204);
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void Q4_30分操作がなければリフレッシュトークンが切れて再発行できない() throws Exception {
            // 最後の操作から30分たった状態にする
            jdbc.update("UPDATE refresh_tokens SET expires_at = now() - interval '1 second' WHERE user_id = ?", userId(username));

            MvcResult result = browser.post("/api/auth/refresh", "");
            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("ログインしてください");
            assertThat(browser.cookie("REFRESH_TOKEN")).isNull();
        }

        @Test
        void 再発行するとリフレッシュトークンの期限が30分後に延びる() throws Exception {
            browser.post("/api/auth/refresh", "");

            List<Long> secondsLeft = jdbc.queryForList(
                    "SELECT extract(epoch FROM expires_at - now())::bigint FROM refresh_tokens WHERE user_id = ?",
                    Long.class, userId(username));
            assertThat(secondsLeft).hasSize(1).allMatch(seconds -> seconds > 29 * 60 && seconds <= 30 * 60);
        }

        @Test
        void ログイン中にAPIを呼んでもCSRF対策のトークンは変わらず_再発行のあとすぐログアウトできる() throws Exception {
            String token = browser.cookie("XSRF-TOKEN");

            browser.get("/api/posts");
            assertThat(browser.post("/api/auth/refresh", "").getResponse().getStatus()).isEqualTo(204);
            assertThat(browser.cookie("XSRF-TOKEN")).isEqualTo(token);

            assertThat(browser.post("/api/auth/logout", "").getResponse().getStatus()).isEqualTo(204);
        }

        @Test
        void リフレッシュトークンがなければ401() throws Exception {
            Browser other = freshBrowser();
            assertThat(other.post("/api/auth/refresh", "").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void 署名が正しくないアクセストークンは使えない() throws Exception {
            String token = browser.cookie("ACCESS_TOKEN");
            String[] parts = token.split("\\.");
            // 中身（ユーザーの id）を書き換えると署名が合わなくなる
            String forged = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "AA." + parts[2];
            Browser attacker = freshBrowser();
            attacker.setCookie("ACCESS_TOKEN", forged);
            assertThat(attacker.get("/api/me").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void 期限切れの記録は定期的に消える() throws Exception {
            jdbc.update("UPDATE refresh_tokens SET expires_at = now() - interval '1 second' WHERE user_id = ?", userId(username));

            tokenService.deleteExpired();

            assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, userId(username)))
                    .isZero();
        }
    }

    @Nested
    class ログインが必要なAPI {

        @Test
        void T5_ログインしていなければ401() throws Exception {
            MvcResult result = browser.get("/api/posts");

            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result, "$.error")).isEqualTo("ログインしてください");
        }
    }

    @Nested
    class ログアウト {

        @Test
        void T21_ログアウトするとログインするまで使えない() throws Exception {
            signup(browser, newUsername());

            MvcResult result = browser.post("/api/auth/logout", "");
            assertThat(result.getResponse().getStatus()).isEqualTo(204);
            assertThat(browser.cookie("ACCESS_TOKEN")).isNull();
            assertThat(browser.cookie("REFRESH_TOKEN")).isNull();
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void ログアウトしたアクセストークンは期限前でもすぐ使えない() throws Exception {
            signup(browser, newUsername());
            String accessToken = browser.cookie("ACCESS_TOKEN");

            browser.post("/api/auth/logout", "");

            // ログアウト前にトークンを盗まれていても、もう使えない
            Browser attacker = freshBrowser();
            attacker.setCookie("ACCESS_TOKEN", accessToken);
            assertThat(attacker.get("/api/me").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void ログアウトしたリフレッシュトークンでは再発行できない() throws Exception {
            signup(browser, newUsername());
            String refreshToken = browser.cookie("REFRESH_TOKEN");

            browser.post("/api/auth/logout", "");

            Browser attacker = freshBrowser();
            attacker.setCookie("REFRESH_TOKEN", refreshToken);
            assertThat(attacker.post("/api/auth/refresh", "").getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        void ほかのブラウザのログインはそのまま使える() throws Exception {
            String username = newUsername();
            String email = signup(browser, username);
            Browser other = freshBrowser();
            other.post("/api/auth/login", loginJson(email, PASSWORD));

            browser.post("/api/auth/logout", "");

            assertThat(other.get("/api/me").getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void ログインしていなくてもログアウトは成功する() throws Exception {
            assertThat(browser.post("/api/auth/logout", "").getResponse().getStatus()).isEqualTo(204);
        }

        @Test
        void CSRF対策のトークンがなければログアウトできない() throws Exception {
            signup(browser, newUsername());

            MvcResult result = browser.postWithoutCsrf("/api/auth/logout", "");
            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(browser.get("/api/me").getResponse().getStatus()).isEqualTo(200);
        }
    }

    private long userId(String username) {
        return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
    }

    private int countUsers() {
        return jdbc.queryForObject("SELECT count(*) FROM users", Integer.class);
    }
}
