package com.example.reizutaimurain.service;

/**
 * 送られた内容が正しくない（400）。入力欄ごとには分けず、message をそのまま画面に返す
 * （docs/api.md「2.1 エラーの形」の { "error": … } の形）
 */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
