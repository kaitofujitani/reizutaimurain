package com.example.reizutaimurain.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT の設定（application.properties の app.jwt.*）
 *
 * @param secret          署名の鍵（Base64）。空なら起動のたびに作る（開発用）
 * @param accessTokenTtl  アクセストークンの期限
 * @param refreshTokenTtl リフレッシュトークンの期限（再発行のたびに延ばす）
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration accessTokenTtl, Duration refreshTokenTtl) {
}
