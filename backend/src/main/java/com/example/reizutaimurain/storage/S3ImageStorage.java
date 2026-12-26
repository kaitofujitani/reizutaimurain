package com.example.reizutaimurain.storage;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.util.Collection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3 に画像を保存・削除し、署名付き URL を作る。開発では同じ使い方ができる RustFS につなぐ */
@Component
public class S3ImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);
    /** バケット名がないときに起動を止める理由 */
    static final String BUCKET_REQUIRED_MESSAGE = "画像を保存するバケット名がありません。環境変数 S3_BUCKET にバケット名を設定してください";

    private final S3Properties properties;
    private final S3Client client;
    private final S3Presigner presigner;

    public S3ImageStorage(S3Properties properties) {
        // バケット名を付け忘れたまま起動しない（既定の名前だと、本物の S3 では他人のバケットに当たって失敗する）
        if (isBlank(properties.bucket())) {
            throw new IllegalStateException(BUCKET_REQUIRED_MESSAGE);
        }
        this.properties = properties;
        Region region = Region.of(properties.region());
        AwsCredentialsProvider credentials = isBlank(properties.accessKey())
                ? DefaultCredentialsProvider.builder().build()
                : StaticCredentialsProvider.create(AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        // RustFS などは「バケット名.ホスト名」の形の URL を使えないので、パスの形（ホスト名/バケット名/キー）にする
        S3Configuration pathStyle = S3Configuration.builder().pathStyleAccessEnabled(!isBlank(properties.endpoint())).build();

        var clientBuilder = S3Client.builder().region(region).credentialsProvider(credentials).serviceConfiguration(pathStyle);
        var presignerBuilder = S3Presigner.builder().region(region).credentialsProvider(credentials).serviceConfiguration(pathStyle);
        if (!isBlank(properties.endpoint())) {
            URI endpoint = URI.create(properties.endpoint());
            clientBuilder.endpointOverride(endpoint);
            presignerBuilder.endpointOverride(endpoint);
        }
        this.client = clientBuilder.build();
        this.presigner = presignerBuilder.build();
    }

    /** 開発の RustFS では、バケットがなければ作る。つながらなくても起動は続ける（画像の保存のときにエラーになる） */
    @EventListener(ApplicationReadyEvent.class)
    public void createBucketIfMissing() {
        if (!properties.createBucket()) {
            return;
        }
        try {
            try {
                client.headBucket(b -> b.bucket(properties.bucket()));
            } catch (NoSuchBucketException e) {
                client.createBucket(b -> b.bucket(properties.bucket()));
                log.info("created bucket {}", properties.bucket());
            }
        } catch (SdkException e) {
            log.warn("cannot create bucket {}: {}", properties.bucket(), e.getMessage());
        }
    }

    @Override
    public void put(String key, byte[] bytes, String contentType) {
        client.putObject(b -> b.bucket(properties.bucket()).key(key).contentType(contentType), RequestBody.fromBytes(bytes));
    }

    @Override
    public void delete(Collection<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        var objects = keys.stream().map(key -> ObjectIdentifier.builder().key(key).build()).toList();
        var response = client.deleteObjects(b -> b.bucket(properties.bucket()).delete(d -> d.objects(objects).quiet(true)));
        if (response.hasErrors() && !response.errors().isEmpty()) {
            throw new IllegalStateException("cannot delete images: " + response.errors());
        }
    }

    @Override
    public String url(String key) {
        return presigner.presignGetObject(b -> b
                        .signatureDuration(properties.presignTtl())
                        .getObjectRequest(g -> g.bucket(properties.bucket()).key(key)))
                .url()
                .toString();
    }

    @PreDestroy
    public void close() {
        presigner.close();
        client.close();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
