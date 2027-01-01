package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * 公開の構成（CloudFront → ALB → コンテナ。docs/infra.md）での動きを、本物のサーバー（Tomcat）で確かめる。
 * CloudFront と ALB のあいだは HTTP なので、ALB は X-Forwarded-Proto に http を付ける。
 * 利用者が HTTPS で来たかは、CloudFront が付ける CloudFront-Forwarded-Proto で分かる
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "FORWARDED_PROTO_HEADER=CloudFront-Forwarded-Proto")
class BehindCloudFrontTest {

    @LocalServerPort
    int port;

    final HttpClient client = HttpClient.newHttpClient();

    @Test
    void CloudFrontがHTTPSで受けたときは_ALBがhttpと伝えてもCookieにSecureを付ける() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/me"))
                .header("CloudFront-Forwarded-Proto", "https")
                .header("X-Forwarded-Proto", "http"));

        assertThat(response.headers().firstValue("Set-Cookie").orElseThrow())
                .startsWith("XSRF-TOKEN=").contains("Secure");
    }

    @Test
    void ヘルスチェックはログインしなくても200を返し_中身の詳細は出さない() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/actuator/health")));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"").doesNotContain("components");
    }

    @Test
    void ヘルスチェックのほかの管理用のページは出さない() throws Exception {
        assertThat(send(HttpRequest.newBuilder(uri("/actuator/env"))).statusCode()).isEqualTo(404);
        assertThat(send(HttpRequest.newBuilder(uri("/actuator/metrics"))).statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
