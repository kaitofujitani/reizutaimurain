# データベース設計書：reizutaimurain（仮）

| 項目 | 内容 |
|---|---|
| 関連資料 | [要件定義書](requirements.md)、[機能一覧](features.md) |
| 更新日 | 2026-12-30 |

## 1. ER図

```mermaid
erDiagram
    users ||--o{ follows : "フォローする"
    users ||--o{ follows : "フォローされる"
    users ||--o{ posts : "投稿する"
    users ||--o{ comments : "コメントする"
    users ||--o{ likes : "いいねする"
    posts ||--o{ post_images : "画像を持つ"
    posts ||--o{ comments : "コメントされる"
    posts ||--o{ likes : "いいねされる"
    users ||--o{ refresh_tokens : "ログインする"

    users {
        bigint id PK
        varchar username UK "@で表示するID"
        text display_name
        varchar email UK
        varchar password_hash "ハッシュ化したパスワード"
        text bio "自己紹介"
        varchar avatar_url "アイコン画像の S3 オブジェクトキー"
        timestamptz created_at
        timestamptz updated_at
    }

    posts {
        bigint id PK
        bigint user_id FK
        text body "最大280文字"
        timestamptz edited_at "本文を編集した日時"
        timestamptz created_at
        timestamptz updated_at
    }

    post_images {
        bigint id PK
        bigint post_id FK
        varchar image_url "S3 オブジェクトキー"
        integer position "表示順 1〜4"
        timestamptz created_at
    }

    comments {
        bigint id PK
        bigint post_id FK
        bigint user_id FK
        text body "最大280文字"
        timestamptz created_at
        timestamptz updated_at
    }

    likes {
        bigint id PK
        bigint post_id FK
        bigint user_id FK
        timestamptz created_at
    }

    follows {
        bigint id PK
        bigint follower_id FK "フォローする人"
        bigint followee_id FK "フォローされる人"
        timestamptz created_at
    }
```

## 2. テーブル定義

DB は PostgreSQL を前提とする。

- `id` は `bigint GENERATED ALWAYS AS IDENTITY`（自動採番）
- 日時は `timestamptz`（タイムゾーン付き）で保存し、表示時に日本時間へ変換する
- 表示名・自己紹介・本文のように「見た目の1文字」で文字数を数える列は `text` にし、文字数はアプリで確かめる。`varchar(n)` は絵文字などを複数の文字として数えるため、正しい入力（例：家族の絵文字 👨‍👩‍👧 は見た目は1文字だが5文字と数える）でも長さを超えてしまう

### users（ユーザー）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| username | varchar(15) | × | UNIQUE | @で表示するID |
| display_name | text | × | | 表示名。1〜50文字（見た目の1文字で数える。アプリで確かめる） |
| email | varchar(255) | × | UNIQUE | ログインに使う |
| password_hash | varchar(255) | × | | ハッシュ化したパスワード（BCrypt） |
| bio | text | ○ | | 自己紹介。160文字まで（アプリで確かめる） |
| avatar_url | varchar(255) | ○ | | アイコン画像の S3 オブジェクトキー。未設定ならデフォルト画像 |
| created_at / updated_at | timestamptz | × | | |

ユニーク制約：`lower(username)`、`lower(email)` … 大文字と小文字だけが違う同じ名前・アドレスを登録できないようにする（式に付けるユニークインデックスで作る）

### posts（投稿）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| user_id | bigint | × | FK → users.id | 投稿者 |
| body | text | × | | 本文。1〜280文字（アプリで確かめる） |
| edited_at | timestamptz | ○ | | 本文を最後に編集した日時。編集していなければ NULL。NULL でなければ「（編集済み）」と表示する |
| created_at / updated_at | timestamptz | × | | |

> 「編集済み」の判定に `updated_at` を使わず `edited_at` を分けるのは、本文の編集以外の理由で行が更新されたときに、誤って「編集済み」と表示しないようにするため。

インデックス：`(created_at, id)`（タイムラインの並び替えと続きの読み込み用）、`(user_id, created_at)`（プロフィールの投稿一覧・「フォロー中」タブ用）

### post_images（投稿画像）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| post_id | bigint | × | FK → posts.id（投稿削除時に一緒に削除） | |
| image_url | varchar(255) | × | | 画像の S3 オブジェクトキー（例：`posts/123/1.jpg`）。表示用の URL は API で組み立てる |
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
| body | text | × | | 本文。1〜280文字（アプリで確かめる） |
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

### follows（フォロー）

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| id | bigint | × | PK | |
| follower_id | bigint | × | FK → users.id | フォローする人 |
| followee_id | bigint | × | FK → users.id | フォローされる人 |
| created_at | timestamptz | × | | フォローした日時。一覧の並び順に使う |

- ユニーク制約：`(follower_id, followee_id)` … 同じ人を2回フォローできないようにする
- CHECK 制約：`follower_id <> followee_id` … 自分自身をフォローできないようにする
- インデックス：`(followee_id, created_at)` … フォロワー一覧・フォロワー数を出す用（`(follower_id, …)` 側はユニーク制約のインデックスを使う）

> 「A が B をフォローしている」を1行で表す。フォロー中の一覧は `follower_id = A`、フォロワーの一覧は `followee_id = A` で取り出せるので、1つのテーブルで両方向を表せる。

### login_attempts（ログインの失敗回数）

[API設計書](api.md)「5.3 ログインの失敗が続いたとき」に使う。ほかのテーブルとはつながらないので、ER図には載せない。

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| email | varchar(255) | × | PK | 小文字にそろえたメールアドレス。登録されていないアドレスも記録する |
| failed_count | integer | × | | 続けて失敗した回数。成功したら行を消す |
| locked_until | timestamptz | ○ | | この日時までログインできない。制限していなければ NULL |
| updated_at | timestamptz | × | | |

### refresh_tokens（リフレッシュトークン）

[API設計書](api.md)「5. ログインの仕組み」に使う。ログインするたびに1行でき、トークンの再発行のたびに古い行を消して新しい行を作る。ログアウトしたら消す。

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| token_hash | char(64) | × | PK | リフレッシュトークンの SHA-256 のハッシュ（16進64文字）。トークンそのものは保存しない（DB の中身を見られても、トークンとして使えない） |
| user_id | bigint | × | FK → users.id（ユーザーを消したら一緒に消す） | 持ち主 |
| expires_at | timestamptz | × | | 期限（作ってから30分）。これを過ぎたら再発行できない |
| created_at | timestamptz | × | | |

インデックス：`user_id`、`expires_at`（期限切れの行を消すため）

### revoked_access_tokens（ログアウトしたアクセストークン）

[API設計書](api.md)「5. ログインの仕組み」に使う。ログアウトしたアクセストークンの番号を、そのトークンの期限（最大5分）まで記録し、そのあいだ使えないようにする。ほかのテーブルとはつながらないので、ER図には載せない。

| カラム | 型 | NULL | 制約 | 説明 |
| --- | --- | --- | --- | --- |
| jti | uuid | × | PK | アクセストークン（JWT）の番号 |
| expires_at | timestamptz | × | | そのアクセストークンの期限。これを過ぎたら行を消してよい |

インデックス：`expires_at`

- 期限が過ぎた `refresh_tokens`・`revoked_access_tokens` の行は、サーバーが10分ごとに消す
- 以前のセッション方式で使っていた `spring_session`・`spring_session_attributes` は、Flyway の V3 で消した

## 3. 件数・一覧の取り出し方

コメント数・いいね数は、まずは**集計で求める**方針にする（データの食い違いが起きず、学習用にはシンプル）。

```sql
-- タイムライン用：投稿ごとのコメント数・いいね数と、自分がいいね済みか
SELECT
  p.*,
  (SELECT COUNT(*) FROM comments c WHERE c.post_id = p.id) AS comments_count,
  (SELECT COUNT(*) FROM likes l WHERE l.post_id = p.id)    AS likes_count,
  (SELECT COUNT(*) FROM likes l WHERE l.post_id = p.id AND l.user_id = :current_user_id) > 0 AS liked_by_me
FROM posts p
ORDER BY p.created_at DESC
LIMIT 20;
```

（2026-12-30 追記）`liked_by_me` は、はじめ `EXISTS (…)` と書いていたが、`COUNT(*) > 0` に変えた。結果は同じだが、`EXISTS` だと PostgreSQL が「多くの投稿を調べる」と見積もって `likes` を全件読み、いいねの総数に比例して遅くなっていた。`COUNT` なら、表示する投稿の分だけを `(post_id, user_id)` のインデックスで調べる。ほかの案との比較（投稿5万件・いいね20万件での「すべて」タブの SQL の時間）は次のとおり。

| 案 | 時間 | 判断 |
|---|---|---|
| `EXISTS`（元の形） | 約4.9ms | `likes` を全件読む |
| **`COUNT(*) > 0`** | 約1.0ms | 採用。インデックスを増やさずに済む |
| `EXISTS` のまま、`likes (user_id, post_id)` のインデックスを足す | 約1.1ms | 速さは同じだが、いいねのたびに書き込むインデックスが増える |
| 表示する20件を先に選んでから、件数などを調べる | 約1.1ms（使い回しの計画では約4.9ms） | SQL を使い回すときの計画（generic plan）では、全件読みに戻る |

投稿数が増えて遅くなったら、posts に `comments_count` / `likes_count` カラムを追加して、作成・削除のたびに増減させる方式（カウンターキャッシュ）を検討する。フォロー数・フォロワー数も同じく、まずは集計で求める。

### 「フォロー中」タブの投稿

自分の投稿と、自分がフォローしている人の投稿を取り出す（件数の列は「すべて」タブと同じなので省略）。

```sql
SELECT p.*
FROM posts p
WHERE p.user_id = :current_user_id
   OR p.user_id IN (SELECT f.followee_id FROM follows f WHERE f.follower_id = :current_user_id)
ORDER BY p.created_at DESC
LIMIT 20;
```

### ユーザー検索

ユーザー名にキーワードを含むユーザーを、大文字と小文字を区別せずに探す（表示名では探さない）。

```sql
SELECT u.*
FROM users u
WHERE u.username ILIKE '%' || :escaped_keyword || '%' ESCAPE '\'
ORDER BY (lower(u.username) = lower(:keyword)) DESC, lower(u.username)
LIMIT 20;
```

- キーワードに含まれる `%` と `_` は、ワイルドカードとして扱われないようにエスケープしてから渡す
  - （2026-12-26 追記）SQL の例をエスケープした形（`:escaped_keyword` と `ESCAPE '\'`）に直した。`\`・`%`・`_` の前に `\` を付けたものを `:escaped_keyword` に渡す（`UserService.escapeLike`）。並び順の完全一致は、エスケープしないキーワード（`:keyword`）で比べる
- 前方一致でない部分一致（`'%…%'`）は普通のインデックスが効かない。ユーザーが増えて遅くなったら、PostgreSQL の拡張 `pg_trgm` で `username` に GIN インデックスを付ける
- 検索結果のフォローボタン（F9-2）のために、自分がフォローしているかも同じ SQL で取る。行ごとに確かめると N+1 問題になる（下の「一覧で1件ごとに SQL を呼ばない」）

```sql
SELECT u.*,
  EXISTS (SELECT 1 FROM follows f WHERE f.follower_id = :current_user_id AND f.followee_id = u.id) AS followed_by_me
FROM users u
WHERE u.username ILIKE '%' || :escaped_keyword || '%' ESCAPE '\'
ORDER BY (lower(u.username) = lower(:keyword)) DESC, lower(u.username)
LIMIT 20;
```

### 一覧で1件ごとに SQL を呼ばない（N+1 問題）

一覧を1回の SQL で取ったあと、行ごとに追加の SQL を呼ぶと、20件の一覧で SQL が 1＋20回になる（N+1 問題）。データが少ないうちは気づきにくく、件数が増えるほど遅くなる。

- 投稿者・件数・自分がいいね済みかなど、1行に1つ決まる値は、上の例のように JOIN やサブクエリで一覧と同じ SQL で取る
- 1行に複数ある値（投稿の画像）は、一覧を取ったあとに `IN` でまとめて1回で取り、アプリ側で投稿ごとに分ける（SQL は全部で2回）
- 画像を一覧の SQL に JOIN しない。1つの投稿が画像の枚数だけの行に分かれ、`LIMIT` が投稿の件数でなく行の数になってしまう

```sql
-- 投稿の画像：一覧で取った投稿の id をまとめて渡す
SELECT post_id, image_url, position
FROM post_images
WHERE post_id IN (:post_ids)
ORDER BY post_id, position;
```

- 画像の表示用 URL（署名付き URL）は、DB を読まずにアプリの中で作れるので、1枚ずつ作ってよい

### 続きの読み込み（20件ずつ）

`OFFSET` ではなく、**最後に表示した投稿の `created_at` と `id` を基準に続きを取る**方式（キーセット方式）にする。読み込みの間に新しい投稿が増えても、同じ投稿が2回出たり抜けたりしないため。

```sql
WHERE (p.created_at, p.id) < (:last_created_at, :last_id)
ORDER BY p.created_at DESC, p.id DESC
LIMIT 20;
```

## 4. 作らないテーブル

- インプレッション（閲覧記録）… 表示しない仕様のため持たない
- リツイート … 機能自体を作らない
- 通知・ブロック・ミュート … 今回は作らない（[機能一覧](features.md)「4. 今後の追加候補」）
