package com.example.reizutaimurain.dto;

import com.example.reizutaimurain.entity.User;

/** A4 ログイン中のユーザー（A1・A2 も同じ形で返す） */
public record MeResponse(String username, String displayName, String avatarUrl, String bio) {

    public static MeResponse from(User user) {
        // avatarUrl：アイコンの変更（F7・A18）を作るときに、S3 の署名付き URL を返すようにする。それまでは常に null
        return new MeResponse(user.getUsername(), user.getDisplayName(), null, user.getBio());
    }
}
