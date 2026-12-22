package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.UpdateProfileRequest;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.AuthService;
import com.example.reizutaimurain.service.UserService;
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
    @GetMapping
    public ResponseEntity<?> me(@AuthenticationPrincipal LoginUser loginUser, CsrfToken csrfToken) {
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
    @PatchMapping("/profile")
    public MeResponse updateProfile(@AuthenticationPrincipal LoginUser loginUser, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(loginUser.getId(), request);
    }

    /** A18：multipart/form-data の image に画像を1つ送る。変えられるのはログイン中のユーザー自身だけ */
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
