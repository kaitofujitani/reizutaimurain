package com.example.reizutaimurain.security;

import com.example.reizutaimurain.service.TokenService.Tokens;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * トークンを入れる Cookie（docs/api.md「5.1 トークンの Cookie」）。
 * どちらも HttpOnly（画面の JavaScript から読めない）・SameSite=Lax・有効期限なし（ブラウザを閉じると消える）。
 * HTTPS で受けたときだけ Secure を付ける
 */
@Component
public class AuthCookies {

    public static final String ACCESS_TOKEN = "ACCESS_TOKEN";
    public static final String REFRESH_TOKEN = "REFRESH_TOKEN";

    /** アクセストークンは API 全体に送る */
    private static final String ACCESS_PATH = "/api";
    /** リフレッシュトークンは再発行とログアウトの API にだけ送る（ほかの API には送らない） */
    private static final String REFRESH_PATH = "/api/auth";

    public void write(HttpServletRequest request, HttpServletResponse response, Tokens tokens) {
        add(response, cookie(request, ACCESS_TOKEN, tokens.accessToken(), ACCESS_PATH).build());
        add(response, cookie(request, REFRESH_TOKEN, tokens.refreshToken(), REFRESH_PATH).build());
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        add(response, cookie(request, ACCESS_TOKEN, "", ACCESS_PATH).maxAge(0).build());
        add(response, cookie(request, REFRESH_TOKEN, "", REFRESH_PATH).maxAge(0).build());
    }

    public Optional<String> read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> cookie.getName().equals(name))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank())
                .findFirst();
    }

    private static ResponseCookie.ResponseCookieBuilder cookie(HttpServletRequest request, String name, String value, String path) {
        // maxAge を付けない：ブラウザを閉じると消える（要件定義書 Q4）
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Lax")
                .path(path);
    }

    private static void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
