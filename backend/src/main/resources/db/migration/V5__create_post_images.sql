-- 投稿の画像（docs/database.md「post_images」）。1つの投稿に4枚まで。投稿を消したら一緒に消す。
-- 画像そのものは S3 に置き、ここには S3 のオブジェクトキー（例：posts/123/1.jpg）だけを持つ
CREATE TABLE post_images (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    post_id    bigint       NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    image_url  varchar(255) NOT NULL,
    -- 表示の順（選んだ順）
    position   integer      NOT NULL CHECK (position BETWEEN 1 AND 4),
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT post_images_post_id_position_key UNIQUE (post_id, position)
);
