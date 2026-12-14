package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.LoginRequest;
import com.example.reizutaimurain.dto.MeResponse;
import com.example.reizutaimurain.dto.SignupRequest;
import com.example.reizutaimurain.security.LoginUser;
import com.example.reizutaimurain.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A1 ユーザー登録・A2 ログイン（docs/api.md）。A3 ログアウトは SecurityConfig の logout が受ける。
 * 画面が JSON で送るので、Spring Security 標準のログイン画面は使わず、ここでログインした状態をセッションに保存する
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final SecurityContextHolderStrategy securityContextHolderStrategy = SecurityContextHolder.getContextHolderStrategy();

    public AuthController(
            AuthService authService,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
    }

    /** A1：登録して、そのままログインした状態にする */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public MeResponse signup(@Valid @RequestBody SignupRequest body, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.signup(body);
        return startSession(authentication, request, response);
    }

    /** A2：メールアドレスとパスワードが合えばログインした状態にする。違えば ApiExceptionHandler が 401 を返す */
    @PostMapping("/login")
    public MeResponse login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.login(body);
        return startSession(authentication, request, response);
    }

    /**
     * ログインした状態をセッションに保存する。その前に、セッションの番号と CSRF 対策のトークンを作り直す
     * （ログイン前の番号やトークンを使い回させない。docs/api.md「5. ログインの仕組み」）
     */
    private MeResponse startSession(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);

        SecurityContext context = securityContextHolderStrategy.createEmptyContext();
        context.setAuthentication(authentication);
        securityContextHolderStrategy.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        // 新しい CSRF 対策のトークンをすぐに作り、Cookie（XSRF-TOKEN）で渡す
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            csrfToken.getToken();
        }

        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        return authService.findUser(loginUser.getId())
                .map(MeResponse::from)
                .orElseThrow();
    }
}
