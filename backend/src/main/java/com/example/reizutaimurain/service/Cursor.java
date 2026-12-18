package com.example.reizutaimurain.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;

/**
 * 続きの読み込みの基準（最後の1件の日時と id）。投稿・コメントの一覧で使う。
 * 画面には中身を使わせないので、まとめて Base64 にする（docs/api.md「2.3 続きの読み込み」）
 */
record Cursor(OffsetDateTime createdAt, long id) {

    String encode() {
        String raw = createdAt.toInstant() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** 前回の nextCursor を読む。null・空なら null（最初の20件）。形が正しくなければ 400 */
    static Cursor decodeOrNull(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            Instant createdAt = Instant.parse(parts[0]);
            return new Cursor(OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC), Long.parseLong(parts[1]));
        } catch (RuntimeException e) {
            throw new InvalidInputException(PostService.BAD_REQUEST_MESSAGE);
        }
    }
}
