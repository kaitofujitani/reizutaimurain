package com.example.reizutaimurain.dto;

/** A13・A14 の返す内容：変えたあとのいいね数と、ログイン中のユーザーがいいね済みか */
public record LikeResponse(long likeCount, boolean likedByMe) {
}
