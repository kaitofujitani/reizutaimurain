package com.example.reizutaimurain.service;

/**
 * 指定した投稿・コメント・ユーザーがない（404）。message をそのまま画面に返す
 * （例：「この投稿は削除されました」。docs/api.md「2.2 状態コード」）
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
