package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.dto.LoginRequest;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.SignupRequest;
import com.example.reizutaimurain.security.AuthCookies;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.AuthService;
import com.example.reizutaimurain.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A1 ユーザー登録・A2 ログイン・A3 ログアウト・A24 トークンの再発行（docs/api.md）。
 * トークンは HttpOnly の Cookie で渡す（画面の JavaScript からは読めない）
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;
    private final AuthCookies authCookies;
    private final CsrfAuthenticationStrategy csrfAuthenticationStrategy;

    public AuthController(AuthService authService, TokenService tokenService, AuthCookies authCookies,
            CsrfAuthenticationStrategy csrfAuthenticationStrategy) {
        this.authService = authService;
        this.tokenService = tokenService;
        this.authCookies = authCookies;
        this.csrfAuthenticationStrategy = csrfAuthenticationStrategy;
    }

    /** A1：登録して、そのままログインした状態にする */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public MeResponse signup(@Valid @RequestBody SignupRequest body, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.signup(body);
        return startLogin(authentication, request, response);
    }

    /** A2：メールアドレスとパスワードが合えばログインした状態にする。違えば ApiExceptionHandler が 401 を返す */
    @PostMapping("/login")
    public MeResponse login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.login(body);
        return startLogin(authentication, request, response);
    }

    /**
     * A24：リフレッシュトークンで2つのトークンを作り直す。画面は API が 401 を返したときに呼び、成功したら元の API を呼び直す。
     * リフレッシュトークンがない・期限切れ・使用済みなら 401（画面はログイン画面へ移る）
     */
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = authCookies.read(request, AuthCookies.REFRESH_TOKEN).orElse(null);
        return tokenService.refresh(refreshToken)
                .<ResponseEntity<?>>map(tokens -> {
                    authCookies.write(request, response, tokens);
                    return ResponseEntity.noContent().build();
                })
                .orElseGet(() -> {
                    authCookies.clear(request, response);
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse("ログインしてください"));
                });
    }

    /**
     * A3：ログアウト。リフレッシュトークンを消し、アクセストークンを期限まで使えないように記録して、Cookie も消す。
     * トークンの期限が切れていても成功として扱う
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        tokenService.revoke(
                authCookies.read(request, AuthCookies.ACCESS_TOKEN).orElse(null),
                authCookies.read(request, AuthCookies.REFRESH_TOKEN).orElse(null));
        authCookies.clear(request, response);
    }

    /** トークンを Cookie で渡す。その前に CSRF 対策のトークンを作り直す（ログイン前のトークンを使い回させない） */
    private MeResponse startLogin(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        authCookies.write(request, response, tokenService.issue(loginUser.getId()));

        csrfAuthenticationStrategy.onAuthentication(authentication, request, response);
        // 新しい CSRF 対策のトークンをすぐに作り、Cookie（XSRF-TOKEN）で渡す
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            csrfToken.getToken();
        }

        return authService.findUser(loginUser.getId())
                .map(MeResponse::from)
                .orElseThrow();
    }
}
