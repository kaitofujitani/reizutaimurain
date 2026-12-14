-- ユーザー（docs/database.md「users」）
-- 表示名・自己紹介は「見た目の1文字」で数えた文字数をアプリで確かめる。
-- varchar(n) は絵文字などを複数の文字として数え、正しい入力でも長さを超えることがあるため text にする
CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      varchar(15)  NOT NULL,
    display_name  text         NOT NULL,
    email         varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    bio           text,
    avatar_url    varchar(255),
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now()
);

-- 大文字と小文字だけが違う同じユーザー名・メールアドレスを登録できないようにする
CREATE UNIQUE INDEX users_username_lower_key ON users (lower(username));
CREATE UNIQUE INDEX users_email_lower_key ON users (lower(email));
