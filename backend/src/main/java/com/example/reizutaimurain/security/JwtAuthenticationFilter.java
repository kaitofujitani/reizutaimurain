package com.example.reizutaimurain.security;

import com.example.reizutaimurain.logging.LogFields;
import com.example.reizutaimurain.service.TokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * リクエストごとに、Cookie のアクセストークンを確かめる。
 * 署名・期限が正しく、ログアウト済みでなければ、ログインしているユーザーとして扱う。
 * 正しくなければ何もしない（ログインが必要な API なら SecurityConfig が 401 を返す）
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final AuthCookies authCookies;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, TokenService tokenService, AuthCookies authCookies) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenService = tokenService;
        this.authCookies = authCookies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        authCookies.read(request, AuthCookies.ACCESS_TOKEN)
                .flatMap(jwtTokenProvider::parse)
                .filter(token -> !tokenService.isRevoked(token.jti()))
                .ifPresent(token -> {
                    var authentication = UsernamePasswordAuthenticationToken.authenticated(
                            new LoginUser(token.userId(), null), null, List.of());
                    SecurityContext context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(authentication);
                    SecurityContextHolder.setContext(context);
                    // このあとのログに、だれの操作かを付ける（消すのは RequestLogFilter）
                    MDC.put(LogFields.USER_ID, String.valueOf(token.userId()));
                });
        chain.doFilter(request, response);
    }
}
