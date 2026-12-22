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

    /** avatarUrl はアイコンの署名付き URL（未設定なら null） */
    public static UserProfileResponse from(UserView user, String avatarUrl) {
        return new UserProfileResponse(
                user.getUsername(), user.getDisplayName(), avatarUrl, user.getBio(),
                user.isFollowedByMe(), user.isMe(), user.getFollowingCount(), user.getFollowerCount());
    }
}
