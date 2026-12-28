package com.example.reizutaimurain.service;

import com.example.reizutaimurain.storage.ImageStorage;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * S3 の画像の後片付けを、データベースのトランザクションに合わせて行う（投稿の画像・アイコンで共通）。
 * S3 はトランザクションで取り消せないので、データベースの結果を見てから消す。トランザクションの中で呼ぶ
 */
@Component
public class ImageCleanup {

    private static final Logger log = LoggerFactory.getLogger(ImageCleanup.class);

    private final ImageStorage imageStorage;

    public ImageCleanup(ImageStorage imageStorage) {
        this.imageStorage = imageStorage;
    }

    /**
     * トランザクションが取り消されたら（例外・コミットの失敗）、keys の画像を消す。
     * keys は、このあと S3 に保存するたびに足してよい（保存の途中で失敗したときも消せるよう、保存する前に足す）
     */
    public void deleteIfRolledBack(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteQuietly(keys);
                }
            }
        });
    }

    /**
     * コミットできたら、keys の画像を消す（投稿の削除・古いアイコン）。
     * 消せなくてもデータベースの変更は取り消さない（画像はだれからも見えなくなるため）。失敗はログに残す
     */
    public void deleteAfterCommit(List<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(keys);
            }
        });
    }

    private void deleteQuietly(List<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        try {
            imageStorage.delete(keys);
        } catch (RuntimeException e) {
            log.atWarn().addKeyValue("image_keys", keys).setCause(e).log("cannot delete images");
        }
    }
}
