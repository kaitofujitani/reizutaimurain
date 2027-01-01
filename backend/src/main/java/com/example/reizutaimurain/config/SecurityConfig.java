package com.example.reizutaimurain.config;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.security.AuthCookies;
import com.example.reizutaimurain.security.JwtAuthenticationFilter;
import com.example.reizutaimurain.security.JwtTokenProvider;
import com.example.reizutaimurain.security.LoginUserDetailsService;
import com.example.reizutaimurain.service.TokenService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * ログインと CSRF 対策の設定（docs/api.md「5. ログインの仕組み」）。
 * JWT 方式：ログイン状態はサーバーに持たず、Cookie のアクセストークン（JWT）をリクエストごとに確かめる。
 */
@Configuration
public class SecurityConfig {

    /** ログインしていない人も使える API。A4 はログインしていなければ自分で 401 を返す */
    private static final String[] PUBLIC_POST = {
            "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout"};

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CsrfTokenRepository csrfTokenRepository,
            JwtTokenProvider jwtTokenProvider,
            TokenService tokenService,
            AuthCookies authCookies,
            JsonMapper jsonMapper) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/me").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        // /api/ 以外はヘルスチェック（/actuator/health）など。画面のファイルは S3 と CloudFront から配信する
                        .anyRequest().permitAll())
                // サーバーにログイン状態（HTTP セッション）を作らない
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider, tokenService, authCookies),
                        UsernamePasswordAuthenticationFilter.class)
                // CSRF 対策：トークンは Cookie で自動で送られるので必要。
                // CSRF のトークンを Cookie（XSRF-TOKEN、画面から読める）で渡し、
                // 画面は GET 以外のときにヘッダー X-XSRF-TOKEN に付けて送る（docs/api.md「5.2」）
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // 標準では「このリクエストでログインした」と判断したときに CSRF のトークンを作り直す。
                        // JWT 方式では、アクセストークンを確かめるたびにそう判断されて毎回トークンが消えてしまうので、
                        // 標準の作り直しは止め、ログイン・登録のときだけ AuthController で作り直す
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .exceptionHandling(exceptions -> exceptions
                        // ログインしていない・アクセストークンの期限切れ：401。画面は再発行（A24）を呼び、だめならログイン画面へ移る
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, jsonMapper, HttpStatus.UNAUTHORIZED, "ログインしてください"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, jsonMapper, HttpStatus.FORBIDDEN,
                                        e instanceof CsrfException ? "画面を読み込み直してください" : "権限がありません")))
                // ログイン・ログアウトは AuthController が JSON で受ける。Spring Security 標準の画面・Basic 認証・ログアウトは使わない
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(LoginUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
        return repository;
    }

    /** ログイン・登録に成功したときに、CSRF 対策のトークンを作り直す（ログイン前のトークンを使い回させない） */
    @Bean
    CsrfAuthenticationStrategy csrfAuthenticationStrategy(CsrfTokenRepository csrfTokenRepository) {
        return new CsrfAuthenticationStrategy(csrfTokenRepository);
    }

    private static void writeError(HttpServletResponse response, JsonMapper jsonMapper, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getWriter(), new ErrorResponse(message));
    }
}
