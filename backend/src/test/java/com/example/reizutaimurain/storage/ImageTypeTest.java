package com.example.reizutaimurain.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 画像の形式の見分け（docs/features/f4-image.md「4. 入力のルール」）の単体テスト */
class ImageTypeTest {

    /** 1文字を1バイトにする（\u0089 → 0x89） */
    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    @ParameterizedTest
    @CsvSource({"GIF87a, GIF", "GIF89a, GIF", "RIFF1234WEBP, WEBP"})
    void 先頭のバイトで形式を決める(String text, ImageType expected) {
        assertThat(ImageType.detect(bytes(text))).contains(expected);
    }

    @Test
    void JPEGとPNGも先頭のバイトで決める() {
        assertThat(ImageType.detect(bytes("\u00FF\u00D8\u00FF\u00E0"))).contains(ImageType.JPEG);
        assertThat(ImageType.detect(bytes("\u0089PNG\r\n\u001A\n"))).contains(ImageType.PNG);
    }

    @ParameterizedTest
    // 空・途中で切れたもの・画像でないもの・RIFF だが WebP でないもの（音声の WAV）
    @ValueSource(strings = {"", "GIF8", "<svg></svg>", "RIFF1234WAVE", "RIFF"})
    void 決めた形式でなければ空(String text) {
        assertThat(ImageType.detect(bytes(text))).isEmpty();
    }
}
