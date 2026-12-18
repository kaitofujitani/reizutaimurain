package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.UserView;

/** プロフィール用のユーザー（docs/api.md「2.4」の UserProfile：UserSummary にフォロー数・フォロワー数を足したもの） */
public record UserProfileResponse(
        String username,
        String displayName,
        String avatarUrl,
        String bio,
        boolean followedByMe,
        boolean me,
        long followingCount,
        long followerCount) {

    public static UserProfileResponse from(UserView user) {
        // avatarUrl：アイコンの変更（F7-2）を作るときに、S3 の署名付き URL を返すようにする。それまでは null
        return new UserProfileResponse(
                user.getUsername(), user.getDisplayName(), null, user.getBio(),
                user.isFollowedByMe(), user.isMe(), user.getFollowingCount(), user.getFollowerCount());
    }
}
