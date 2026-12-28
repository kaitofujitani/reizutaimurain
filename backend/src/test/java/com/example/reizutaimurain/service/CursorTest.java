package com.example.reizutaimurain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** 続きの読み込みの基準（docs/api.md「2.3」）の単体テスト */
class CursorTest {

    @Test
    void 文字列にして読み直すと_マイクロ秒まで同じ値に戻る() {
        // PostgreSQL の日時はマイクロ秒まで持つ。落とすと、続きで投稿が抜けたり重なったりする
        Cursor cursor = new Cursor(OffsetDateTime.parse("2026-12-28T01:02:03.123456Z"), 42);

        assertThat(Cursor.decodeOrNull(cursor.encode())).isEqualTo(cursor);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void 指定がなければ_最初から読む(String value) {
        assertThat(Cursor.decodeOrNull(value)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"日時でない|1", "2026-12-28T00:00:00Z", "2026-12-28T00:00:00Z|abc"})
    void 中身の形が正しくなければ断る(String raw) {
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> Cursor.decodeOrNull(value)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void Base64でなければ断る() {
        assertThatThrownBy(() -> Cursor.decodeOrNull("!!!")).isInstanceOf(InvalidInputException.class);
    }
}
