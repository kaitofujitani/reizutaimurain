package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.reizutaimurain.security.JwtTokenProvider.AccessToken;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;

/** 構造化ログ（docs/operations.md「2. ログの設計」）のテスト。標準出力に出た文字を、実際に JSON として読んで確かめる */
@ExtendWith(OutputCaptureExtension.class)
class RequestLogTest extends ControllerUnitTest {

    private static final String REQUEST_LOG = "request completed";
    private static final Cookie LOGGED_IN = new Cookie("ACCESS_TOKEN", "secret-access-token");

    @BeforeEach
    void setUp() {
        when(jwtTokenProvider.parse("secret-access-token"))
                .thenReturn(Optional.of(new AccessToken(ME, UUID.randomUUID(), Instant.now().plusSeconds(60))));
    }

    /** message が同じログを、JSON として読む。JSON でない行があれば、ここで失敗する */
    private static List<Map<String, Object>> logs(CapturedOutput output, String message) {
        return output.getOut().lines()
                .filter(line -> !line.isBlank())
                .map(line -> JsonPath.<Map<String, Object>>read(line, "$"))
                .filter(log -> message.equals(log.get("message")))
                .toList();
    }

    private static Object field(Map<String, Object> log, String path) {
        return JsonPath.read(log, "$." + path);
    }

    @Test
    void APIが呼ばれるたびに_だれが何を呼んでどうなったかを1行のJSONで出す(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/posts/10").cookie(LOGGED_IN));

        List<Map<String, Object>> logs = logs(output, REQUEST_LOG);
        assertThat(logs).hasSize(1);
        Map<String, Object> log = logs.getFirst();
        assertThat(log).containsEntry("level", "INFO").containsEntry("service", "reizutaimurain")
                .containsEntry("usr.id", "1").containsKey("@timestamp");
        assertThat(field(log, "http.method")).isEqualTo("GET");
        assertThat(field(log, "http.url_details.path")).isEqualTo("/api/posts/10");
        assertThat(field(log, "http.status_code")).isEqualTo(200);
        assertThat(((Number) log.get("duration")).longValue()).isPositive();
    }

    @Test
    void ログインしていないときも出し_ユーザーは付けない(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/posts"));

        Map<String, Object> log = logs(output, REQUEST_LOG).getFirst();
        assertThat(field(log, "http.status_code")).isEqualTo(401);
        assertThat(log).doesNotContainKey("usr.id");
    }

    @Test
    void 思わぬエラーの原因とリクエストのログを_同じ番号でたどれる(CapturedOutput output) throws Exception {
        when(postService.get(ME, 10)).thenThrow(new IllegalStateException("原因"));

        String requestId = mockMvc.perform(get("/api/posts/10").cookie(LOGGED_IN))
                .andReturn().getResponse().getHeader("X-Request-Id");

        Map<String, Object> error = logs(output, "unexpected error").getFirst();
        Map<String, Object> request = logs(output, REQUEST_LOG).getFirst();
        assertThat(requestId).isNotBlank();
        assertThat(error).containsEntry("request_id", requestId).containsEntry("usr.id", "1");
        assertThat((String) error.get("stack_trace")).contains("IllegalStateException", "原因");
        // 500 番台は、あとで絞り込めるよう ERROR にする
        assertThat(request).containsEntry("request_id", requestId).containsEntry("level", "ERROR");
    }

    @Test
    void ログインの確認の途中で失敗しても_500として原因と一緒に出す(CapturedOutput output) {
        when(tokenService.isRevoked(any())).thenThrow(new IllegalStateException("DB につながらない"));

        assertThatThrownBy(() -> mockMvc.perform(get("/api/posts").cookie(LOGGED_IN)))
                .isInstanceOf(IllegalStateException.class);

        Map<String, Object> log = logs(output, REQUEST_LOG).getFirst();
        assertThat(log).containsEntry("level", "ERROR").containsKey("request_id");
        assertThat(field(log, "http.status_code")).isEqualTo(500);
        assertThat((String) log.get("stack_trace")).contains("DB につながらない");
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void 番号はリクエストごとに変わり_次のリクエストに前の人の情報を残さない(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/posts").cookie(LOGGED_IN));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        mockMvc.perform(get("/api/posts"));

        List<Map<String, Object>> logs = logs(output, REQUEST_LOG);
        assertThat(logs.get(0).get("request_id")).isNotEqualTo(logs.get(1).get("request_id"));
        assertThat(logs.get(1)).doesNotContainKey("usr.id");
    }

    @Test
    void 秘密の値と利用者が入力した内容は出さない(CapturedOutput output) throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("bad credentials"));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"yamada@example.com\", \"password\": \"password123\"}").with(csrf()));
        mockMvc.perform(get("/api/users?q=himitsu").cookie(LOGGED_IN));

        assertThat(logs(output, REQUEST_LOG)).hasSize(2);
        assertThat(output.getOut())
                .doesNotContain("yamada@example.com", "password123", "secret-access-token", "himitsu");
    }

    @Test
    void API以外のファイルの読み込みは出さない(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/favicon.ico"));

        assertThat(output.getOut()).doesNotContain(REQUEST_LOG);
    }
}
