package com.example.reizutaimurain.logging;

/**
 * 構造化ログの項目名（docs/operations.md「2. ログの設計」）。
 * あとで Datadog につなげられるよう、Datadog の標準の名前（usr.id・http・duration など）に合わせる
 */
public final class LogFields {

    /** 以下の2つは MDC に入れ、同じリクエストのログ全部に付ける */
    public static final String REQUEST_ID = "request_id";
    public static final String USER_ID = "usr.id";

    static final String HTTP = "http";
    /** かかった時間。Datadog の標準に合わせてナノ秒（1ミリ秒 = 1,000,000） */
    static final String DURATION = "duration";

    private LogFields() {
    }
}
