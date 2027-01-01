package com.example.reizutaimurain.storage;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 画像の保存先の設定（application.properties の app.s3.*。docs/api.md「1.5 環境変数」）
 *
 * @param bucket       バケット名
 * @param region       リージョン
 * @param endpoint     接続先。空なら AWS の S3。開発では RustFS（http://localhost:9000）
 * @param accessKey    鍵。開発の RustFS のときだけ使う。空なら AWS SDK の決まった探し方（ECS のタスクの IAM ロールなど）で読む
 * @param secretKey    鍵の秘密の値。accessKey と同じ
 * @param createBucket true ならバケットがないとき起動時に作る（開発の RustFS 用）
 * @param presignTtl   署名付き URL の有効期限
 */
@ConfigurationProperties("app.s3")
public record S3Properties(
        String bucket,
        String region,
        String endpoint,
        String accessKey,
        String secretKey,
        boolean createBucket,
        Duration presignTtl) {
}
