package com.example.reizutaimurain.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * refresh_tokens と revoked_access_tokens の読み書き。SQL は src/main/resources/mapper/TokenMapper.xml
 */
@Mapper
public interface TokenMapper {

    // ---- リフレッシュトークン ----

    void insertRefreshToken(@Param("tokenHash") String tokenHash, @Param("userId") long userId,
            @Param("expiresAt") Instant expiresAt);

    /**
     * 期限内のリフレッシュトークンを消し、持ち主のユーザー id を返す（再発行で使い切る）。
     * なければ・期限切れなら空。消すのと確かめるのを1つの SQL で行い、同じトークンで2回再発行させない
     */
    Optional<Long> deleteValidRefreshToken(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    void deleteRefreshToken(@Param("tokenHash") String tokenHash);

    int deleteExpiredRefreshTokens(@Param("now") Instant now);

    // ---- ログアウトしたアクセストークン ----

    void insertRevokedAccessToken(@Param("jti") UUID jti, @Param("expiresAt") Instant expiresAt);

    boolean isAccessTokenRevoked(@Param("jti") UUID jti);

    int deleteExpiredRevokedAccessTokens(@Param("now") Instant now);
}
