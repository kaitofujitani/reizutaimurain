package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.UserView;

/** 一覧用のユーザー（docs/api.md「2.4」の UserSummary）。me が true なら画面はフォローボタンを出さない */
public record UserSummaryResponse(
        String username, String displayName, String avatarUrl, String bio, boolean followedByMe, boolean me) {

    public static UserSummaryResponse from(UserView user) {
        // avatarUrl：アイコンの変更（F7-2）を作るときに、S3 の署名付き URL を返すようにする。それまでは null
        return new UserSummaryResponse(
                user.getUsername(), user.getDisplayName(), null, user.getBio(), user.isFollowedByMe(), user.isMe());
    }
}
