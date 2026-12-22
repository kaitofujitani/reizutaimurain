package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.UserView;

/** 一覧用のユーザー（docs/api.md「2.4」の UserSummary）。me が true なら画面はフォローボタンを出さない */
public record UserSummaryResponse(
        String username, String displayName, String avatarUrl, String bio, boolean followedByMe, boolean me) {

    /** avatarUrl はアイコンの署名付き URL（未設定なら null） */
    public static UserSummaryResponse from(UserView user, String avatarUrl) {
        return new UserSummaryResponse(
                user.getUsername(), user.getDisplayName(), avatarUrl, user.getBio(), user.isFollowedByMe(), user.isMe());
    }
}
