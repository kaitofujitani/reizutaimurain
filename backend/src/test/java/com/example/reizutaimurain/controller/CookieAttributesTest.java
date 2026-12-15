package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Cookie の属性（docs/api.md「5.1 トークンの Cookie」「5.2 CSRF 対策」）を、本物のサーバー（Tomcat）で確かめる。
 * MockMvc は Set-Cookie の属性を本物どおりに組み立てないため、ここだけ HTTP で呼ぶ
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CookieAttributesTest {

    @LocalServerPort
    int port;

    final HttpClient client = HttpClient.newHttpClient();

    @Test
    void CSRF対策のトークンのCookieは画面から読めて_SameSiteはLax() throws Exception {
        HttpResponse<String> response = get("/api/me", null);

        String xsrf = setCookie(response, "XSRF-TOKEN").orElseThrow();
        assertThat(xsrf).doesNotContain("HttpOnly").contains("SameSite=Lax");
    }

    @Test
    void T25_トークンのCookieは有効期限なし_HttpOnly_SameSiteはLax() throws Exception {
        HttpResponse<String> response = signup(null);

        for (String name : List.of("ACCESS_TOKEN", "REFRESH_TOKEN")) {
            String cookie = setCookie(response, name).orElseThrow();
            // 画面の JavaScript から読めない（XSS でトークンを盗まれない）
            assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax");
            // 有効期限を付けない：ブラウザを閉じると消え、ログアウトした状態になる（要件定義書 Q4）
            assertThat(cookie).doesNotContain("Max-Age").doesNotContain("Expires");
            // 開発中の http では Secure を付けない
            assertThat(cookie).doesNotContain("Secure");
        }
    }

    @Test
    void リフレッシュトークンは再発行とログアウトのAPIにだけ送る() throws Exception {
        HttpResponse<String> response = signup(null);

        assertThat(setCookie(response, "ACCESS_TOKEN").orElseThrow()).contains("Path=/api");
        assertThat(setCookie(response, "REFRESH_TOKEN").orElseThrow()).contains("Path=/api/auth");
    }

    @Test
    void ALBがHTTPSで受けたときはSecureを付ける() throws Exception {
        HttpResponse<String> response = signup("https");

        assertThat(setCookie(response, "ACCESS_TOKEN").orElseThrow()).contains("Secure");
        assertThat(setCookie(response, "REFRESH_TOKEN").orElseThrow()).contains("Secure");
    }

    /** A4 で CSRF 対策のトークンを受け取り、新しいユーザーを登録して、そのレスポンスを返す */
    private HttpResponse<String> signup(String forwardedProto) throws Exception {
        HttpResponse<String> me = get("/api/me", forwardedProto);
        String token = cookieValue(setCookie(me, "XSRF-TOKEN").orElseThrow());

        String username = "ck_" + System.nanoTime() % 1_000_000_000L; // 15文字まで
        String json = """
                {"username": "%s", "displayName": "テスト", "email": "%s@example.com", "password": "password123"}
                """.formatted(username, username);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri("/api/auth/signup"))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (forwardedProto != null) {
            request.header("X-Forwarded-Proto", forwardedProto);
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(201);
        return response;
    }

    private HttpResponse<String> get(String path, String forwardedProto) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
        if (forwardedProto != null) {
            request.header("X-Forwarded-Proto", forwardedProto);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static Optional<String> setCookie(HttpResponse<?> response, String name) {
        List<String> lines = response.headers().allValues("Set-Cookie");
        return lines.stream().filter(line -> line.startsWith(name + "=")).reduce((a, b) -> b);
    }

    private static String cookieValue(String setCookie) {
        return setCookie.split(";", 2)[0].split("=", 2)[1];
    }
}
