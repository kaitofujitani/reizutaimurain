package com.example.reizutaimurain.service;

import com.example.reizutaimurain.storage.ImageType;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.web.multipart.MultipartFile;

/**
 * 送られてきた画像1枚。形式と大きさを確かめたもの（docs/features/f4-image.md「4. 入力のルール」）。
 * 投稿の画像（F4）とアイコン（F7）で同じルールを使う
 *
 * @param bytes 画像の中身
 * @param type  先頭のバイトで決めた形式
 */
public record UploadedImage(byte[] bytes, ImageType type) {

    /** 1枚の大きさの上限（5MB） */
    static final long MAX_BYTES = 5L * 1024 * 1024;
    /** 形式違い（400）と大きすぎる（413）のどちらも、この文を画面に出す */
    public static final String MESSAGE = "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください";

    /** 5MB を超えたら 413、JPEG・PNG・GIF・WebP でなければ（空のファイルも）400 */
    static UploadedImage from(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw new PayloadTooLargeException(MESSAGE);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ImageType type = ImageType.detect(bytes).orElseThrow(() -> new InvalidInputException(MESSAGE));
        return new UploadedImage(bytes, type);
    }
}
