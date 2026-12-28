package com.example.reizutaimurain.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * API が呼ばれるたびに、結果を1行のログに出す（docs/operations.md「2. ログの設計」）。
 * リクエストごとの番号を MDC（同じ処理のログ全部に付く値）に入れるので、途中で出たログも同じ番号でたどれる。
 * ログインの確認（Spring Security）で断ったものも残すため、いちばん外側で動かす
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

    /** ログの番号を画面にも返すヘッダー。問い合わせを受けたときに、この番号でログを探せる */
    static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final Logger log = LoggerFactory.getLogger(RequestLogFilter.class);

    /** 画面のファイル（JavaScript・画像など）の読み込みは残さない */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 送られてきた番号は使わない（にせの番号でログを混ぜられないようにする）
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.nanoTime();
        MDC.put(LogFields.REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            chain.doFilter(request, response);
            write(request, response.getStatus(), startedAt, null);
        } catch (IOException | ServletException | RuntimeException e) {
            // Controller に届く前の失敗（ログインの確認で DB につながらないなど）。このあとサーバーが 500 を返す
            write(request, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, startedAt, e);
            throw e;
        } finally {
            // スレッドは使い回されるので、次のリクエストに残さない
            MDC.remove(LogFields.REQUEST_ID);
            MDC.remove(LogFields.USER_ID);
        }
    }

    /** ? より後ろ（検索のキーワードなど）と、送られてきた本文・Cookie は、個人の情報や秘密の値を含むので出さない */
    private static void write(HttpServletRequest request, int status, long startedAt, Exception cause) {
        log.atLevel(status >= 500 ? Level.ERROR : Level.INFO)
                .addKeyValue(LogFields.HTTP, Map.of(
                        "method", request.getMethod(),
                        "status_code", status,
                        "url_details", Map.of("path", request.getRequestURI())))
                .addKeyValue(LogFields.DURATION, System.nanoTime() - startedAt)
                .setCause(cause)
                .log("request completed");
    }
}
