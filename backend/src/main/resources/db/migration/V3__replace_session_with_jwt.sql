-- ログインの方式をセッション方式から JWT（アクセストークン＋リフレッシュトークン）に変える（docs/api.md「5. ログインの仕組み」）
-- V2 で作った Spring Session のテーブルは使わなくなるので消す（main に入った V2 は書き換えない）
DROP TABLE spring_session_attributes;
DROP TABLE spring_session;

-- リフレッシュトークン（docs/database.md「refresh_tokens」）。
-- トークンそのものは保存せず SHA-256 のハッシュだけを持つ（DB の中身を見られても、トークンとしては使えない）
CREATE TABLE refresh_tokens (
    token_hash char(64)    PRIMARY KEY,
    user_id    bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user_id_idx ON refresh_tokens (user_id);
CREATE INDEX refresh_tokens_expires_at_idx ON refresh_tokens (expires_at);

-- ログアウトしたアクセストークン（docs/database.md「revoked_access_tokens」）。
-- アクセストークンの期限（5分）が来るまで記録し、そのあいだ使えないようにする
CREATE TABLE revoked_access_tokens (
    jti        uuid        PRIMARY KEY,
    expires_at timestamptz NOT NULL
);
CREATE INDEX revoked_access_tokens_expires_at_idx ON revoked_access_tokens (expires_at);
