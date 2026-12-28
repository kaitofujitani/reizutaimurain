package com.example.reizutaimurain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 文字数の数え方と、空白・改行の扱いの単体テスト（docs/api.md「2. 共通のルール」）。Spring も DB も使わない */
class TextLengthTest {

    @ParameterizedTest
    @CsvSource({
            "'', 0",
            "abc, 3",
            "あいう, 3",
            // サロゲートペア（Java の length では 2）
            "👍, 1",
            // 家族の絵文字（3つの絵文字をつないだもの。Java の length では 8）
            "👨‍👩‍👧, 1",
            "あ👍b, 3",
    })
    void 文字数は見た目の1文字で数える(String text, int expected) {
        assertThat(TextLength.graphemes(text)).isEqualTo(expected);
    }

    @Test
    void 結合文字は前の文字と合わせて1文字と数える() {
        // 「か」と、結合用の濁点（U+3099）
        assertThat(TextLength.graphemes("か\u3099")).isEqualTo(1);
    }

    @Test
    void 改行も1文字と数える() {
        assertThat(TextLength.graphemes("あ\nい")).isEqualTo(3);
    }

    @ParameterizedTest
    // 空・半角スペース・改行とタブ・全角スペース・NBSP・BOM
    @ValueSource(strings = {"", "   ", " \r\n\t", "\u3000", "\u00A0", "\uFEFF"})
    void 空白と改行だけなら空として扱う(String text) {
        assertThat(TextLength.isBlank(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "  あ  ", "\n👍\n"})
    void 空白でない文字が1つでもあれば空ではない(String text) {
        assertThat(TextLength.isBlank(text)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"山田 太郎", "  山田 太郎\n", "\u00A0山田 太郎\u3000", "\uFEFF山田 太郎\uFEFF"})
    void 前後の空白だけを取り除き_間の空白は残す(String text) {
        assertThat(TextLength.strip(text)).isEqualTo("山田 太郎");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\u00A0\u3000\uFEFF"})
    void 空白だけなら取り除くと空になる(String text) {
        assertThat(TextLength.strip(text)).isEmpty();
    }

    @Test
    void 改行はLFにそろえ_ほかの文字は変えない() {
        assertThat(TextLength.normalizeNewlines(" 1行目\r\n2行目\r3行目\n4行目 "))
                .isEqualTo(" 1行目\n2行目\n3行目\n4行目 ");
        // 続けて改行しても、数は減らさない
        assertThat(TextLength.normalizeNewlines("a\r\n\r\nb")).isEqualTo("a\n\nb");
    }
}
