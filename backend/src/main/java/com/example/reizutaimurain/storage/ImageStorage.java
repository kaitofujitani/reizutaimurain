package com.example.reizutaimurain.storage;

import java.util.Collection;

/**
 * 画像の保存先（S3）の読み書き（docs/api.md「1.2」の ImageStorage）。
 * 本物は S3ImageStorage。テストでは S3 につながない偽物に差し替える
 */
public interface ImageStorage {

    /** 画像を key（S3 のオブジェクトキー）に保存する。失敗したら例外を投げる */
    void put(String key, byte[] bytes, String contentType);

    /** 画像を消す。ないキーがあっても例外にしない */
    void delete(Collection<String> keys);

    /** 画面に返す、期限付きの署名付き URL を作る（S3 には通信しない） */
    String url(String key);

    /** key が null（アイコンが未設定など）なら null、それ以外は署名付き URL */
    default String urlOrNull(String key) {
        return key == null ? null : url(key);
    }
}
