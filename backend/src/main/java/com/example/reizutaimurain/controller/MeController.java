package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A4 ログイン中のユーザーを取得する（docs/api.md） */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AuthService authService;

    public MeController(AuthService authService) {
        this.authService = authService;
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
        return authService.findUser(loginUser.getId())
                .<ResponseEntity<?>>map(user -> ResponseEntity.ok(MeResponse.from(user)))
                .orElseGet(MeController::unauthorized);
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse("ログインしてください"));
    }
}
