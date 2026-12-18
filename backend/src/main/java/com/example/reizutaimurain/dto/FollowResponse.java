package com.example.reizutaimurain.dto;

/** A19・A20 の返す内容：変えたあとの状態と、相手のフォロワー数 */
public record FollowResponse(boolean followedByMe, long followerCount) {
}
