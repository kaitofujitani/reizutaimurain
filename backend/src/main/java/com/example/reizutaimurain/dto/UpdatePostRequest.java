package com.example.reizutaimurain.dto;

/**
 * A8 投稿の本文を編集するときに送る内容。
 * 変えられるのは本文だけ。images は「画像を送ってきたら 400 にする」ために受け取る（docs/api.md「A8」）
 */
public record UpdatePostRequest(String body, Object images) {
}
