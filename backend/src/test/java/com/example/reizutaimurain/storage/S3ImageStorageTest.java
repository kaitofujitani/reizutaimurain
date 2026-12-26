package com.example.reizutaimurain.storage;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * S3ImageStorage の起動時の確かめ（docs/api.md「1.5 環境変数」）。
 * バケット名を付け忘れたまま起動すると、本物の S3 では他人のバケットに当たるので、起動しない。
 * S3 にはつながない（作るだけでは通信しない）
 */
class S3ImageStorageTest {

    private static S3Properties properties(String bucket, String endpoint) {
        return new S3Properties(bucket, "ap-southeast-2", endpoint, null, null, false, Duration.ofHours(1));
    }

    @Test
    void 本物のS3につなぐときにバケット名がなければ_理由を出して起動しない() {
        assertThatThrownBy(() -> new S3ImageStorage(properties("", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("画像を保存するバケット名がありません。環境変数 S3_BUCKET にバケット名を設定してください");
        assertThatThrownBy(() -> new S3ImageStorage(properties(null, null)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new S3ImageStorage(properties("  ", "")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void バケット名があれば起動できる() {
        assertThatCode(() -> new S3ImageStorage(properties("reizutaimurain-images-test", ""))).doesNotThrowAnyException();
        // 開発の RustFS（接続先あり）も同じ
        assertThatCode(() -> new S3ImageStorage(properties("reizutaimurain-images", "http://localhost:9000")))
                .doesNotThrowAnyException();
    }
}
