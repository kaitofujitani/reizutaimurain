package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.validation.GraphemeLength;
import com.example.reizutaimurain.validation.MaxBytes;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A1 ユーザー登録で受け取る内容。入力のルールとエラーの文言は docs/features/f1-auth.md「4. 入力のルール」
 */
public record SignupRequest(
        @NotNull(message = USERNAME_MESSAGE)
        @Pattern(regexp = "[A-Za-z0-9_]{3,15}", message = USERNAME_MESSAGE)
        String username,

        @GraphemeLength(min = 1, max = 50, message = "1〜50文字で入力してください")
        String displayName,

        @NotNull(message = EMAIL_MESSAGE)
        @Pattern(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+", message = EMAIL_MESSAGE)
        @Size(max = 255, message = EMAIL_MESSAGE)
        String email,

        @NotNull(message = PASSWORD_MESSAGE)
        @Size(min = 8, message = PASSWORD_MESSAGE)
        @MaxBytes(value = 72, message = "長すぎます（半角72文字まで）")
        String password) {

    static final String USERNAME_MESSAGE = "3〜15文字の英数字と _ で入力してください";
    static final String EMAIL_MESSAGE = "メールアドレスの形で入力してください";
    static final String PASSWORD_MESSAGE = "8文字以上で入力してください";
}
