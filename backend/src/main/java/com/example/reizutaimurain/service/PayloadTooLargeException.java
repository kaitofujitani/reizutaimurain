package com.example.reizutaimurain.service;

/** 画像が大きすぎる（413。docs/api.md「2.2 状態コード」）。message をそのまま画面に返す */
public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(String message) {
        super(message);
    }
}
