-- 投稿・コメント・いいね・フォロー（docs/database.md「2. テーブル定義」）。
-- タイムライン（F2）でコメント数・いいね数と「フォロー中」タブを出すため、操作の API より先にテーブルを作る。
-- 投稿の画像（post_images）は、画像の投稿（F4）を作るときに足す。
-- 本文は「見た目の1文字」で数えた文字数をアプリで確かめるので text にする

-- 投稿（docs/database.md「posts」）
CREATE TABLE posts (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint      NOT NULL REFERENCES users (id),
    body       text        NOT NULL,
    -- 本文を最後に編集した日時。NULL でなければ「（編集済み）」と表示する
    edited_at  timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
-- タイムラインの並び替えと続きの読み込み用
CREATE INDEX posts_created_at_id_idx ON posts (created_at, id);
-- プロフィールの投稿一覧・「フォロー中」タブ用
CREATE INDEX posts_user_id_created_at_idx ON posts (user_id, created_at);

-- コメント（docs/database.md「comments」）。投稿を消したら一緒に消す
CREATE TABLE comments (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    post_id    bigint      NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    user_id    bigint      NOT NULL REFERENCES users (id),
    body       text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX comments_post_id_created_at_idx ON comments (post_id, created_at);

-- いいね（docs/database.md「likes」）。同じ人が同じ投稿に2回いいねできない
CREATE TABLE likes (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    post_id    bigint      NOT NULL REFERENCES posts (id) ON DELETE CASCADE,
    user_id    bigint      NOT NULL REFERENCES users (id),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT likes_post_id_user_id_key UNIQUE (post_id, user_id)
);

-- フォロー（docs/database.md「follows」）。「follower_id が followee_id をフォローしている」を1行で表す
CREATE TABLE follows (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    follower_id bigint      NOT NULL REFERENCES users (id),
    followee_id bigint      NOT NULL REFERENCES users (id),
    created_at  timestamptz NOT NULL DEFAULT now(),
    -- 同じ人を2回フォローできない（follower_id 側の検索にもこのインデックスを使う）
    CONSTRAINT follows_follower_id_followee_id_key UNIQUE (follower_id, followee_id),
    -- 自分自身はフォローできない
    CONSTRAINT follows_not_self CHECK (follower_id <> followee_id)
);
-- フォロワー一覧・フォロワー数用
CREATE INDEX follows_followee_id_created_at_idx ON follows (followee_id, created_at);
