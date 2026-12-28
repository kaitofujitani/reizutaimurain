package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.config.OpenApiConfig;
import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.AuthService;
import com.example.reizutaimurain.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** A4 ログイン中のユーザーを取得する・A17 自分の表示名・自己紹介を変える・A18 自分のアイコンを変える（docs/api.md） */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AuthService authService;
    private final UserService userService;

    public MeController(AuthService authService, UserService userService) {
        this.authService = authService;
        this.userService = userService;
    }

    /**
     * 画面は起動したときに最初にこれを呼ぶ。ログインしていなければ 401。
     * ログインしていなくても CSRF 対策のトークンを Cookie（XSRF-TOKEN）で渡し、ログイン・登録の API に付けられるようにする
     */
    @Tag(name = OpenApiConfig.TAG_AUTH)
    @Operation(summary = "A4 ログイン中のユーザーを取得する",
            description = "ログインしていなくても、CSRF 対策のトークンを Cookie（XSRF-TOKEN）で渡す")
    @ApiResponse(responseCode = "200", description = "ログイン中のユーザー",
            content = @Content(schema = @Schema(implementation = MeResponse.class)))
    @ApiResponse(responseCode = "401", description = "ログインしていない")
    @GetMapping
    public ResponseEntity<?> me(@AuthenticationPrincipal LoginUser loginUser, @Parameter(hidden = true) CsrfToken csrfToken) {
        csrfToken.getToken();
        if (loginUser == null) {
            return unauthorized();
        }
        return authService.findMe(loginUser.getId())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(MeController::unauthorized);
    }

    /**
     * A17：変える項目だけ送る。ルール違反は ApiExceptionHandler が 400（fields 付き）で返す。
     * 変えられるのはログイン中のユーザー自身だけ（URL にユーザーを入れないので、他人のプロフィールは変えられない）
     */
    @Tag(name = OpenApiConfig.TAG_USER)
    @Operation(summary = "A17 自分の表示名・自己紹介を変える", description = "変える項目だけ送る")
    @ApiResponse(responseCode = "200", description = "変えたあとのユーザー")
    @ApiResponse(responseCode = "400", description = "入力のルール違反（fields に欄ごとの理由）")
    @PatchMapping("/profile")
    public MeResponse updateProfile(@AuthenticationPrincipal LoginUser loginUser, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(loginUser.getId(), request);
    }

    /** A18：multipart/form-data の image に画像を1つ送る。変えられるのはログイン中のユーザー自身だけ */
    @Tag(name = OpenApiConfig.TAG_USER)
    @Operation(summary = "A18 自分のアイコンを変える", description = "multipart/form-data の image に画像を1つ送る（JPEG・PNG・GIF・WebP、5MB まで）")
    @ApiResponse(responseCode = "200", description = "変えたあとのユーザー（avatarUrl は署名付き URL）")
    @ApiResponse(responseCode = "400", description = "画像がない・形式が違う")
    @ApiResponse(responseCode = "413", description = "画像が5MBを超えている")
    @PutMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MeResponse updateAvatar(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(name = "image", required = false) MultipartFile image) {
        return userService.updateAvatar(loginUser.getId(), image);
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse("ログインしてください"));
    }
}
