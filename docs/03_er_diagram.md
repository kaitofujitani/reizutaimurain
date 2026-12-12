# ER図・テーブル定義

## 1. ER図

```mermaid
erDiagram
    users ||--o{ posts : "投稿する"
    users ||--o{ comments : "コメントする"
    users ||--o{ likes : "いいねする"
    posts ||--o{ post_images : "画像を持つ"
    posts ||--o{ comments : "コメントされる"
    posts ||--o{ likes : "いいねされる"

    users {
        bigint id PK
        varchar username UK "@で表示するID"
        varchar display_name
        varchar email UK
        varchar password_hash "ハッシュ化したパスワード"
        varchar bio "自己紹介"
        varchar avatar_url "アイコン画像"
        timestamptz created_at
        timestamptz updated_at
    }

    posts {
        bigint id PK
        bigint user_id FK
        varchar body "最大140文字"
        timestamptz created_at
        timestamptz updated_at
    }

    post_images {
        bigint id PK
        bigint post_id FK
        varchar image_url
        integer position "表示順 1〜4"
        timestamptz created_at
    }

    comments {
        bigint id PK
        bigint post_id FK
        bigint user_id FK
        varchar body "最大140文字"
        timestamptz created_at
        timestamptz updated_at
    }

    likes {
        bigint id PK
        bigint post_id FK
        bigint user_id FK
        timestamptz created_at
    }
```

## 2. テーブル定義

DB は PostgreSQL を前提とする。

- `id` は `bigint GENERATED ALWAYS AS IDENTITY`（自動採番）
- 日時は `timestamptz`（タイムゾーン付き）で保存し、表示時に日本時間へ変換する

### users（ユーザー）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| username | varchar(15) | × | UNIQUE | @で表示するID |
| display_name | varchar(50) | × | | 表示名 |
| email | varchar(255) | × | UNIQUE | ログインに使う |
| password_hash | varchar(255) | × | | ハッシュ化したパスワード（BCrypt） |
| bio | varchar(160) | ○ | | 自己紹介 |
| avatar_url | varchar(255) | ○ | | 未設定ならデフォルト画像 |
| created_at / updated_at | timestamptz | × | | |

### posts（投稿）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| user_id | bigint | × | FK → users.id | 投稿者 |
| body | varchar(140) | × | | 本文 |
| created_at / updated_at | timestamptz | × | | |

インデックス：`created_at`（タイムラインの並び替え用）、`(user_id, created_at)`（プロフィールの投稿一覧用）

### post_images（投稿画像）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| post_id | bigint | × | FK → posts.id（投稿削除時に一緒に削除） | |
| image_url | varchar(255) | × | | 保存先のパス / URL |
| position | integer | × | CHECK (1〜4) | 表示順 |
| created_at | timestamptz | × | | |

ユニーク制約：`(post_id, position)`

> 画像を posts に直接持たせず別テーブルにしているのは、1投稿に複数枚（最大4枚）付けられるようにするため。

### comments（コメント）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| post_id | bigint | × | FK → posts.id（投稿削除時に一緒に削除） | |
| user_id | bigint | × | FK → users.id | コメントした人 |
| body | varchar(140) | × | | 本文 |
| created_at / updated_at | timestamptz | × | | |

インデックス：`(post_id, created_at)`

### likes（いいね）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| post_id | bigint | × | FK → posts.id（投稿削除時に一緒に削除） | |
| user_id | bigint | × | FK → users.id | いいねした人 |
| created_at | timestamptz | × | | |

ユニーク制約：`(post_id, user_id)` … 同じ人が同じ投稿に2回いいねできないようにする

## 3. 件数の求め方

コメント数・いいね数は、まずは**集計で求める**方針にする（データの食い違いが起きず、学習用にはシンプル）。

```sql
-- タイムライン用：投稿ごとのコメント数・いいね数と、自分がいいね済みか
SELECT
  p.*,
  (SELECT COUNT(*) FROM comments c WHERE c.post_id = p.id) AS comments_count,
  (SELECT COUNT(*) FROM likes l WHERE l.post_id = p.id)    AS likes_count,
  EXISTS (SELECT 1 FROM likes l WHERE l.post_id = p.id AND l.user_id = :current_user_id) AS liked_by_me
FROM posts p
ORDER BY p.created_at DESC
LIMIT 20;
```

投稿数が増えて遅くなったら、posts に `comments_count` / `likes_count` カラムを追加して、作成・削除のたびに増減させる方式（カウンターキャッシュ）を検討する。

## 4. 作らないテーブル

- インプレッション（閲覧記録）… 表示しない仕様のため持たない
- リツイート … 機能自体を作らない
- フォロー … 今回はタイムラインを全体表示にするため不要（将来は `follows(follower_id, followee_id)` を追加する想定）
