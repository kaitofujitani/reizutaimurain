package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.validation.GraphemeLength;

/**
 * A17 自分の表示名・自己紹介を変えるときに送る内容。変える項目だけ送る（送らなかった項目は null で、変えない）。
 * 入力のルールとエラーの文言は docs/features/f7-profile.md「4. 入力のルール」
 */
public record UpdateProfileRequest(
        @GraphemeLength(min = 1, max = 50, nullable = true, message = "1〜50文字で入力してください")
        String displayName,

        @GraphemeLength(max = 160, nullable = true, message = "160文字までで入力してください")
        String bio) {
}
