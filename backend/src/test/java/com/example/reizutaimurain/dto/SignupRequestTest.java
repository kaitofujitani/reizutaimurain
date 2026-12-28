package com.example.reizutaimurain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** ユーザー登録の入力のルール（docs/features/f1-auth.md「4. 入力のルール」）の境界値のテスト。Spring は使わない */
class SignupRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static boolean valid(String field, String value) {
        return validator.validateValue(SignupRequest.class, field, value).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"2, false", "3, true", "15, true", "16, false"})
    void ユーザー名は3文字から15文字(int length, boolean expected) {
        assertThat(valid("username", "a".repeat(length))).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"やまだ", "yama-da", "yama da", "yamada\n"})
    void ユーザー名に英数字とアンダーバー以外は使えない(String username) {
        assertThat(valid("username", username)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, true", "50, true", "51, false"})
    void 表示名は1文字から50文字(int length, boolean expected) {
        assertThat(valid("displayName", "あ".repeat(length))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"255, true", "256, false"})
    void メールアドレスは255文字まで(int length, boolean expected) {
        String domain = "@example.com";
        assertThat(valid("email", "a".repeat(length - domain.length()) + domain)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"7, false", "8, true", "72, true", "73, false"})
    void パスワードは8文字から72バイト(int length, boolean expected) {
        assertThat(valid("password", "a".repeat(length))).isEqualTo(expected);
    }

    @Test
    void パスワードの上限は_文字数ではなくバイト数で数える() {
        // 全角は1文字3バイト
        assertThat(valid("password", "あ".repeat(24))).isTrue();
        assertThat(valid("password", "あ".repeat(25))).isFalse();
    }
}
