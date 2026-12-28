package com.example.reizutaimurain.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.reizutaimurain.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** API 仕様書（springdoc-openapi。docs/api.md「1.6」）。開発中だけ出し、本番の設定では出さない */
class ApiDocsTest {

    /** 開発中（./gradlew bootRun と同じく、仕様書を出す設定） */
    @Nested
    @Import(TestcontainersConfiguration.class)
    @SpringBootTest(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
    @AutoConfigureMockMvc
    class Enabled {

        @Autowired
        MockMvc mockMvc;

        @Test
        void ログインしていなくても仕様書を読める() throws Exception {
            MvcResult result = get("/v3/api-docs");
            assertThat(result.getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void API設計書のA1からA24までが全部載っている() throws Exception {
            String json = get("/v3/api-docs").getResponse().getContentAsString();
            List<String> summaries = JsonPath.read(json, "$.paths.*.*.summary");

            List<String> numbers = summaries.stream().map(summary -> summary.split(" ")[0]).sorted().toList();
            List<String> expected = IntStream.rangeClosed(1, 24).mapToObj(n -> "A" + n).sorted().toList();
            assertThat(numbers).isEqualTo(expected);
        }

        @Test
        void ログインが要らないAPIにだけ鍵のマークがない() throws Exception {
            String json = get("/v3/api-docs").getResponse().getContentAsString();

            List<String> publicApis = JsonPath.read(json, "$.paths.*.*[?(@.security && @.security.length() == 0)].summary");
            assertThat(publicApis).containsExactlyInAnyOrder(
                    "A1 ユーザー登録する", "A2 ログインする", "A3 ログアウトする",
                    "A4 ログイン中のユーザーを取得する", "A24 トークンを再発行する");
        }

        @Test
        void エラーの返事はどれもエラーの形で書いてある() throws Exception {
            String json = get("/v3/api-docs").getResponse().getContentAsString();

            // 共通で書き足す 401 と、Controller に書いた 404（形を書かなくても、成功のときの形にならない）
            assertThat((String) JsonPath.read(json,
                    "$.paths['/api/posts'].get.responses['401'].content['application/json'].schema.$ref"))
                    .isEqualTo("#/components/schemas/ErrorResponse");
            List<Map<String, Object>> responsesOfEachApi = JsonPath.read(json, "$.paths.*.*.responses");
            List<String> errorSchemas = responsesOfEachApi.stream()
                    .flatMap(responses -> responses.entrySet().stream())
                    .filter(response -> response.getKey().startsWith("4") || response.getKey().startsWith("5"))
                    .map(response -> JsonPath.<String>read(response.getValue(), "$.content['application/json'].schema.$ref"))
                    .toList();
            assertThat(errorSchemas).isNotEmpty().containsOnly("#/components/schemas/ErrorResponse");
        }

        @Test
        void SwaggerUIの画面を開ける() throws Exception {
            assertThat(get("/swagger-ui/index.html").getResponse().getStatus()).isEqualTo(200);
        }

        @Test
        void SwaggerUIはCSRF対策のトークンを付けて送る設定になっている() throws Exception {
            // springdoc は、Cookie XSRF-TOKEN を読んでヘッダー X-XSRF-TOKEN に付ける処理を、画面の初期設定の JavaScript に入れる
            String script = get("/swagger-ui/swagger-initializer.js").getResponse().getContentAsString();
            assertThat(script).contains("XSRF-TOKEN").contains("X-XSRF-TOKEN");
        }

        private MvcResult get(String url) throws Exception {
            return mockMvc.perform(MockMvcRequestBuilders.get(url)).andReturn();
        }
    }

    /** 本番（環境変数 API_DOCS_ENABLED を付けない既定の設定） */
    @Nested
    @Import(TestcontainersConfiguration.class)
    @SpringBootTest
    @AutoConfigureMockMvc
    class Disabled {

        @Autowired
        MockMvc mockMvc;

        @Test
        void 仕様書もSwaggerUIも出さない() throws Exception {
            assertThat(mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs")).andReturn().getResponse().getStatus())
                    .isEqualTo(404);
            assertThat(mockMvc.perform(MockMvcRequestBuilders.get("/swagger-ui/index.html")).andReturn().getResponse().getStatus())
                    .isEqualTo(404);
        }
    }
}
