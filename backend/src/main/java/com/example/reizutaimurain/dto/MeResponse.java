package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.User;

/** A4 ログイン中のユーザー（A1・A2 も同じ形で返す） */
public record MeResponse(String username, String displayName, String avatarUrl, String bio) {

    /** avatarUrl はアイコンの署名付き URL（未設定なら null） */
    public static MeResponse from(User user, String avatarUrl) {
        return new MeResponse(user.getUsername(), user.getDisplayName(), avatarUrl, user.getBio());
    }
}
