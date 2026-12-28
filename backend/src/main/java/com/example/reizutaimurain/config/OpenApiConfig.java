package com.example.reizutaimurain.config;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.security.AuthCookies;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 仕様書（OpenAPI）の全体の設定（docs/api.md「1.6」）。各 API の説明は Controller の注釈に書く。
 * 仕様書のページを出すかどうかは application.properties の springdoc.*.enabled で決める（本番は出さない）
 */
@Configuration
public class OpenApiConfig {

    /** まとまり（タグ）の名前。先頭の番号で、Swagger UI でも API 設計書と同じ順に並ぶ */
    public static final String TAG_AUTH = "1. ログイン（A1〜A4・A24）";
    public static final String TAG_POST = "2. 投稿（A5〜A9）";
    public static final String TAG_COMMENT = "3. コメント（A10〜A12）";
    public static final String TAG_LIKE = "4. いいね（A13・A14）";
    public static final String TAG_USER = "5. ユーザー・プロフィール・フォロー（A15〜A23）";

    private static final String COOKIE_AUTH = "cookieAuth";
    private static final String ERROR_SCHEMA = "ErrorResponse";

    /** ログインしていなくても呼べる API（SecurityConfig と同じ）。「メソッド パス」で書く */
    private static final Set<String> PUBLIC_OPERATIONS = Set.of(
            "POST /api/auth/signup", "POST /api/auth/login", "POST /api/auth/refresh", "POST /api/auth/logout",
            "GET /api/me");

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("reizutaimurain API")
                        .version("v1")
                        .description("""
                                テキスト中心のタイムライン型 SNS の API。コードから自動で作っている（設計の考え方は docs/api.md）。

                                **ログイン**：A2 ログイン（または A1 登録）に成功すると、トークンが HttpOnly の Cookie で届き、\
                                以降の API ではブラウザが自動で送る。この画面で試すときも、先に A2 を実行すればほかの API を試せる。

                                **CSRF 対策**：GET 以外では、Cookie `XSRF-TOKEN` の値をヘッダー `X-XSRF-TOKEN` に付ける必要がある\
                                （この画面は自動で付ける）。Cookie がまだないときは、先に A4（GET /api/me）を実行する。

                                **エラー**：`{ "error": "理由", "fields": { "欄": "理由" } }` の形で返す（fields は入力欄ごとの理由があるときだけ）。"""))
                .components(new Components()
                        .addSecuritySchemes(COOKIE_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name(AuthCookies.ACCESS_TOKEN)
                                .description("アクセストークン（JWT・5分）。A2 ログインで Cookie に入る。画面から値を入れる必要はない")))
                .addSecurityItem(new SecurityRequirement().addList(COOKIE_AUTH));
    }

    /**
     * どの API にも共通のエラー（401・403）を書き足し、エラーの返事はすべて ErrorResponse の形にする
     * （Controller の @ApiResponse には状態コードと説明だけを書けばよいようにする）。
     * ログインが要らない API からは、鍵のマーク（セキュリティの指定）を外す
     */
    @Bean
    OpenApiCustomizer commonErrorResponses() {
        return openApi -> {
            Map<String, Schema> schemas = ModelConverters.getInstance().read(ErrorResponse.class);
            schemas.forEach(openApi.getComponents()::addSchemas);

            openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                boolean isPublic = PUBLIC_OPERATIONS.contains(method + " " + path);
                if (isPublic) {
                    operation.setSecurity(List.of());
                } else {
                    addIfAbsent(operation, "401", "ログインしていない・アクセストークンの期限切れ（画面は A24 で再発行して呼び直す）");
                }
                if (method != PathItem.HttpMethod.GET) {
                    addIfAbsent(operation, "403", "CSRF 対策のトークンがない・違う（「画面を読み込み直してください」）");
                }
                // springdoc は、@ApiResponse に形を書かないと成功のときの形（戻り値の型）を入れてしまうので、エラーは必ず ErrorResponse にする
                operation.getResponses().forEach((status, response) -> {
                    if (isError(status)) {
                        response.setContent(errorContent());
                    }
                });
            }));
        };
    }

    private static void addIfAbsent(Operation operation, String status, String description) {
        ApiResponses responses = operation.getResponses();
        if (!responses.containsKey(status)) {
            responses.addApiResponse(status, new ApiResponse().description(description));
        }
    }

    private static boolean isError(String status) {
        return status.startsWith("4") || status.startsWith("5");
    }

    private static Content errorContent() {
        return new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA)));
    }
}
