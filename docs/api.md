# API設計書：reizutaimurain（仮）

| 項目 | 内容 |
|---|---|
| 関連資料 | [要件定義書](requirements.md)（「9. システム構成の概要」）、[機能一覧](features.md)、[データベース設計書](database.md)、[技術スタック選定書](tech-stack.md)、[インフラ構成書](infra.md) |
| 更新日 | 2027-01-01 |

画面（React）とサーバー（Spring Boot）のあいだでやりとりする API と、サーバーの作りをまとめた資料です。各機能の決まりごとは、機能ごとの機能定義書（[features/](features.md)）を正とします。

---

## 1. サーバーの全体像

### 1.1 構成

```mermaid
flowchart LR
  B[ブラウザ<br>React の画面] -- "HTTPS<br>JSON・画像" --> S[Spring Boot]
  S -- "SQL（MyBatis）" --> D[(PostgreSQL)]
  S -- "画像の保存・削除<br>署名付き URL の発行" --> I[(S3)]
  B -. "画像の表示<br>（署名付き URL）" .-> I
```

- Spring Boot の役割は、データを読み書きする API。画面のファイル（React をビルドした HTML・JavaScript など）は、公開時は S3 に置いて CloudFront で配信する（2027-01-01 に変更。それまでは Spring Boot から配信する予定だった）
- 画面と API を同じドメイン（CloudFront）で返すので、URL がそろい、別サイト間の通信の設定（CORS）がいらない
- 画像は Spring Boot が受け取って S3 に保存する。表示のときは、Spring Boot が期限付きの URL（署名付き URL）を作って返し、ブラウザがその URL で S3 から直接読み込む

### 1.2 サーバーの中の分担

```mermaid
flowchart LR
  C[Controller<br>API の受け口・入力のチェック] --> SV[Service<br>処理の中身・権限の確認・トランザクション]
  SV --> R[Repository<br>データベースの読み書き]
  SV --> ST[ImageStorage<br>S3 の読み書き]
  R --> D[(PostgreSQL)]
  ST --> I[(S3)]
```

- **Controller**：URL ごとに API を受け、送られた内容を確かめて Service を呼ぶ
- **Service**：処理の中身を書く。「自分の投稿か」などの権限の確認もここで行う。複数のテーブルを書き換える処理はトランザクションで行う
- **Repository**：MyBatis でデータベースを読み書きする。Java にはメソッドだけを書いた Mapper のインターフェースを置き、SQL は `src/main/resources/mapper/` の XML ファイルに書く
- **ImageStorage**：S3 への保存・削除と、署名付き URL の発行をまとめる。テストのときは S3 につながない偽物に差し替えられるようにする

### 1.3 フォルダ構成（予定）

```text
/
├── frontend/                              画面（React + TypeScript + Vite）
│   ├── src/
│   │   ├── main.tsx                       画面の起点
│   │   ├── App.tsx                        URL と画面の対応（React Router）
│   │   ├── api/                           API を呼ぶ処理（機能ごとに分ける）
│   │   ├── types.ts                       API でやりとりするデータの型
│   │   ├── pages/                         画面（S1〜S8 に対応）
│   │   └── components/                    画面の部品（投稿の表示・フォローボタンなど）
│   ├── package.json
│   └── vite.config.ts                     開発中は /api を Spring Boot（8080）に転送する
├── backend/                               サーバー（Java + Spring Boot）
│   ├── src/main/java/com/example/reizutaimurain/
│   │   ├── controller/                    Auth・Me・Post・Comment・Like・User・Follow の各 Controller と、エラーを 2章の形で返す ApiExceptionHandler
│   │   ├── service/                       処理の中身
│   │   ├── repository/                    MyBatis の Mapper（データベースを読み書きするメソッド）
│   │   ├── entity/                        テーブルの1行を表すクラス（User・Post・PostImage・Comment・Like・Follow）
│   │   ├── dto/                           API で受け取る内容・返す内容の形
│   │   ├── security/                      ログイン中のユーザー（LoginUser）と、ログインのときにユーザーを探す処理
│   │   ├── logging/                       API が呼ばれるたびに1行出すログ（RequestLogFilter）と、ログの項目名（operations.md 2章）
│   │   ├── validation/                    入力のルールの確認（見た目の1文字で数える文字数など）
│   │   ├── storage/                       ImageStorage（S3）
│   │   └── config/                        SecurityConfig（ログイン・CSRF）など
│   ├── src/main/resources/
│   │   ├── application.properties         設定（環境変数を読み込む）
│   │   ├── mapper/                        MyBatis の SQL（UserMapper.xml など）
│   │   └── db/migration/                  Flyway のテーブル作成・変更の SQL（V1__…sql から順に）
│   ├── src/test/java/                     テスト
│   ├── compose.yaml                       開発用の PostgreSQL（5432）と S3 の代わり（RustFS・9000。当初の予定は MinIO）
│   └── build.gradle
└── docs/                                  設計資料
```

### 1.4 開発と公開の流れ

| 場面 | 動かし方 |
|---|---|
| 開発 | `backend` で `docker compose up -d`（PostgreSQL と RustFS。当初の予定は MinIO）、`./gradlew bootRun`（8080）。`frontend` で `npm run dev`（5173）。画面からの `/api` は Vite が 8080 に転送するので、本番と同じ URL のまま開発できる。起動はスキル `/dev-up` を使う |
| 公開 | 画面：① `frontend` をビルド ② できたファイルを S3 に置く ③ CloudFront のキャッシュを消す。サーバー：① `backend` を Docker イメージにする ② ECR に送る ③ ECS（Fargate）のコンテナを新しいイメージに入れ替える。AWS の構成は [インフラ構成書](infra.md) |

- 開発では S3 の代わりに、S3 と同じ使い方ができる **MinIO** を Docker で動かす。AWS の費用がかからず、本物のバケットを汚さない。接続先は環境変数 `S3_ENDPOINT` で切り替える
  - （2026-12-22 追記）MinIO の Docker イメージが Docker Hub から消えて手に入らなくなったため、同じく S3 と同じ使い方ができる **RustFS**（`rustfs/rustfs`）にした。使い方と考え方は MinIO と同じ
  - `./gradlew bootRun` は、`S3_ENDPOINT` が未設定なら RustFS（`http://localhost:9000`）につなぎ、鍵は `compose.yaml` の開発用の値を使う（`build.gradle`）。バケットは起動時に作る。本物の S3 で確かめるときは `S3_ENDPOINT` を空にして起動する（`S3_ENDPOINT= S3_BUCKET=バケット名 ./gradlew bootRun`。鍵は `aws login` などで手元に用意したものを使う）
    - （2026-12-26 追記）`aws login` のログイン情報を AWS SDK が読むには `software.amazon.awssdk:signin` が要るため、`build.gradle` に入れた。`aws login` しておけば、鍵を環境変数に入れずにそのまま起動できる
    - （2026-12-26 追記）本物の S3 での確認は、シドニーのバケットで行った（東京は組織のルールで使えないため。[インフラ構成書](infra.md)「2. 構成図」の「リージョンについて」）。そのときは `S3_REGION=ap-southeast-2` も付けて起動する
  - テストは S3 にも RustFS にもつながず、メモリーに保存する偽物（`FakeImageStorage`）を使う。CI に AWS の鍵は要らない

### 1.5 環境変数

パスワードや接続情報は、コードや GitHub に置かない。本番では Parameter Store からコンテナ（ECS Fargate）の環境変数に渡す（[インフラ構成書](infra.md)「5. 主な設定と選んだ理由」）。

| 名前 | 内容 | 開発での値 |
|---|---|---|
| `DB_URL` | PostgreSQL の接続先（`jdbc:postgresql://…`） | 未設定なら開発用 DB（`localhost:5432`） |
| `DB_USERNAME` | データベースのユーザー名 | 開発用の値 |
| `DB_PASSWORD` | データベースのパスワード | 開発用の値 |
| `S3_BUCKET` | 画像を保存するバケット名。（2026-12-26 追記）本物の S3 では必須で、未設定なら理由を出して起動しない（既定の名前だと、バケット名は世界で1つなので他人のバケットに当たるため） | 未設定なら `reizutaimurain-images`（RustFS に起動時に作る。`./gradlew bootRun` が入れる） |
| `S3_REGION` | バケットのリージョン | `ap-northeast-1`（本物の S3 で確かめたときはシドニーの `ap-southeast-2`） |
| `S3_ENDPOINT` | S3 の接続先。未設定なら AWS の S3 | `http://localhost:9000`（RustFS。`./gradlew bootRun` が未設定のとき入れる） |
| `JWT_SECRET` | アクセストークン（JWT）の署名の鍵。Base64 で32バイト以上。**本番では必ず設定する** | 未設定なら起動のたびに鍵を作る（再起動するとアクセストークンは使えなくなるが、再発行で戻る） |
| `API_DOCS_ENABLED` | （2026-12-28 追記）API 仕様書のページ（1.6）を出すか。未設定なら出さない（本番は設定しない） | `true`（`./gradlew bootRun` が未設定のとき入れる） |
| `FORWARDED_PROTO_HEADER` | （2027-01-01 追記）利用者が HTTPS で来たかを伝えるヘッダーの名前。本番は `CloudFront-Forwarded-Proto` を渡す（5.1） | 未設定なら `X-Forwarded-Proto` |

- AWS のアクセスキーは環境変数に置かない。本番は ECS のタスクに付けた IAM ロールの権限を使う。開発の RustFS（当初の予定は MinIO）の鍵は `compose.yaml` の開発用の値を使う

### 1.6 API 仕様書の自動生成（Swagger。2026-12-28 追記）

Controller のコードから、API 仕様書（OpenAPI 3.1 の形式）を **springdoc-openapi** で自動で作る。コードを直すと仕様書も変わるので、手で書き直す必要がない。

| 見る場所 | 内容 |
|---|---|
| http://localhost:8080/swagger-ui.html | 画面（Swagger UI）。API の一覧・送る内容・返す内容を見られ、その場で試せる |
| http://localhost:8080/v3/api-docs | 機械が読む仕様書（JSON） |

- **この資料との分担**：この資料（API設計書）は「どう作るかを決めた設計」で、考え方・決まりごと・処理の順番などを書く。Swagger は「今のコードから作った最新の仕様書」で、URL・送る値・返す形・状態コードを正確に示す。食い違ったら、どちらを正とするかを決めてそろえる（スキル `/quality-review` の観点 1）
- **開発中だけ出す**：本番では出さない。API の一覧を外に見せず、試しに呼べる入口を増やさないため。`API_DOCS_ENABLED`（1.5）が未設定なら出さず、`./gradlew bootRun` は `true` にする（`build.gradle`）。出さないときは `404`
- **ログインと CSRF**：仕様書のページは、ログインしていなくても見られる（`/api/` で始まらないので、`SecurityConfig` の対象外）。画面から試すときは、A4 を実行して CSRF の Cookie を受け取り、A2 でログインすると、ほかの API も試せる。GET 以外では、Swagger UI が Cookie `XSRF-TOKEN` の値をヘッダー `X-XSRF-TOKEN` に付けて送る（`springdoc.swagger-ui.csrf.enabled`）
- **書き方**：各 API には `@Operation` で番号付きの名前（例：「A6 投稿する」）と説明を、`@ApiResponse` で起きる状態コードと理由を書く。まとまり（タグ）は番号順に並べる（`config/OpenApiConfig`）。401（ログインが要る API）・403（GET 以外の CSRF）は、`OpenApiConfig` が全部の API にまとめて書き足し、エラーの返事はすべて 2.1 の形（`ErrorResponse`）にする
- **テスト**：`ApiDocsTest` で、A1〜A24 が全部載っていること、ログインなしで見られること、出さない設定では `404` になることを確かめる

---

## 2. 共通のルール

- URL は `/api/` で始める
- データのやりとりは JSON（画像を送るときだけ `multipart/form-data`）。項目名はキャメルケース（`displayName`）にし、データベースの列名（`display_name`）との変換はサーバーで行う
- 日時は ISO 8601 の UTC（`"2026-12-14T01:00:00Z"`）で返す。日本時間への変換と「5分前」などの表示は画面で行う
- ログインまわりの API（A1〜A4・A24）以外は、ログインしていない（アクセストークンがない・期限切れ・ログアウト済み）と `401` を返す
- 送られた内容は、[画面設計書](screens.md)「3. 入力のルール」と各機能定義書のルールで、サーバーでも確かめる（Bean Validation の注釈と Service の確認）
- 文字数は、見た目の1文字を1文字として数える（[F3 投稿](features/f3-post.md)「4. 入力のルール」）
- SQL には、送られた値を直接埋め込まない。値はプレースホルダーとして渡す（SQL インジェクション対策）。検索のキーワードは `%`・`_` をエスケープしてから渡す
- `GET` 以外の API では、CSRF 対策のトークンをヘッダーに付けて送る（5章）
- 他人の投稿・コメントを変えようとしたときは `403` を返す。存在しないものは `404`
- （2026-12-28 追記）すべての API の応答に、ヘッダー `X-Request-Id`（リクエストごとの番号）を付ける。同じ番号でサーバーのログを探せる（[運用設計書](operations.md)「2. ログの設計」）

### 2.1 エラーの形

```json
{ "error": "1〜280文字で入力してください" }
```

入力欄ごとにエラーを出す API（ユーザー登録・プロフィール編集）では、欄ごとの理由も返す。

```json
{
  "error": "入力に誤りがあります",
  "fields": {
    "username": "すでに使われています",
    "password": "8文字以上で入力してください"
  }
}
```

### 2.2 状態コード

| 状態コード | 意味 |
|---|---|
| `200` | 成功（内容を返す） |
| `201` | 作成した |
| `204` | 成功（返す内容はない） |
| `400` | 送られた内容が正しくない（入力のルール違反など） |
| `401` | ログインしていない、アクセストークンの期限が切れた（画面は A24 で再発行して呼び直す）、またはメールアドレス・パスワードが違う |
| `403` | 権限がない（他人の投稿を消すなど）、または CSRF 対策のトークンがない・正しくない |
| `404` | 指定した投稿・コメント・ユーザーがない |
| `409` | ユーザー名・メールアドレスがすでに使われている |
| `413` | 画像が大きすぎる |
| `429` | ログインの失敗が続いたため、しばらくログインできない |
| `500` | サーバーのエラー |

### 2.3 続きの読み込み（20件ずつ）

一覧を返す API は、20件ずつ次の形で返す。

```json
{
  "items": [ /* 20件まで */ ],
  "nextCursor": "MjAyNi0xMi0xNFQwMTowMDowMFp8MTIz"
}
```

- 続きは、`nextCursor` の値を `?cursor=` に付けて呼ぶ。`nextCursor` が `null` なら続きはない（画面は「もっと見る」を出さない）
- `nextCursor` は、最後の1件の日時と ID をまとめた文字列（中身は画面では使わない）。読み込みの間に新しい行が増えても、同じものが2回出たり抜けたりしない（[データベース設計書](database.md)「続きの読み込み」）
- ユーザー検索（A23）だけは、並び順が日時ではないので `?page=` の番号で続きを読む（4章 A23）

### 2.4 よく返すデータの形

#### 投稿（Post）

```json
{
  "id": 123,
  "author": {
    "username": "yamada",
    "displayName": "山田 太郎",
    "avatarUrl": "https://…（署名付き URL）"
  },
  "body": "今日はいい天気！",
  "images": [
    { "url": "https://…（署名付き URL）", "position": 1 }
  ],
  "commentCount": 3,
  "likeCount": 12,
  "likedByMe": true,
  "mine": false,
  "createdAt": "2026-12-14T01:00:00Z",
  "editedAt": null
}
```

- `mine`：ログイン中のユーザーの投稿なら `true`。画面はこれを見て「編集」「削除」ボタンを出す
- `editedAt`：編集していなければ `null`。値があれば画面は「（編集済み）」と出す
- `avatarUrl`：アイコンが未設定なら `null`（画面が決まった画像を出す）。設定してあれば、画像と同じく期限付きの署名付き URL（UserSummary・UserProfile・A4 の Me も同じ）
- インプレッション数・リツイートの数は返さない（持っていない）

#### コメント（Comment）

```json
{
  "id": 456,
  "postId": 123,
  "author": { "username": "sato", "displayName": "佐藤 花子", "avatarUrl": null },
  "body": "いいですね！",
  "mine": true,
  "createdAt": "2026-12-14T01:05:00Z"
}
```

#### ユーザー（一覧用：UserSummary）

```json
{
  "username": "yamada",
  "displayName": "山田 太郎",
  "avatarUrl": null,
  "bio": "よろしくお願いします",
  "followedByMe": false,
  "me": false
}
```

- `me`：ログイン中のユーザー自身なら `true`。画面はフォローボタンを出さない

#### ユーザー（プロフィール用：UserProfile）

UserSummary の項目に、次を足したもの。

```json
{
  "followingCount": 12,
  "followerCount": 34
}
```

---

## 3. API 一覧

| No. | メソッド | URL | 内容 | 機能 | ログイン |
|---|---|---|---|---|---|
| A1 | `POST` | `/api/auth/signup` | ユーザー登録する | F1-1 | 不要 |
| A2 | `POST` | `/api/auth/login` | ログインする | F1-2 | 不要 |
| A3 | `POST` | `/api/auth/logout` | ログアウトする | F1-3 | 不要（期限切れでも成功する） |
| A4 | `GET` | `/api/me` | ログイン中のユーザーを取得する | F1-4 | 不要（未ログインなら `401`） |
| A5 | `GET` | `/api/posts` | タイムラインを取得する（`?tab=all` / `following`） | F2 | 必要 |
| A6 | `POST` | `/api/posts` | 投稿する（画像も一緒に送る） | F3-1・F4-1 | 必要 |
| A7 | `GET` | `/api/posts/{id}` | 投稿を1件取得する | F3-2 | 必要 |
| A8 | `PATCH` | `/api/posts/{id}` | 投稿の本文を編集する | F3-4 | 必要 |
| A9 | `DELETE` | `/api/posts/{id}` | 投稿を削除する | F3-3 | 必要 |
| A10 | `GET` | `/api/posts/{id}/comments` | コメントの一覧を取得する | F5-2 | 必要 |
| A11 | `POST` | `/api/posts/{id}/comments` | コメントする | F5-1 | 必要 |
| A12 | `DELETE` | `/api/comments/{id}` | コメントを削除する | F5-3 | 必要 |
| A13 | `PUT` | `/api/posts/{id}/like` | いいねする | F6-1 | 必要 |
| A14 | `DELETE` | `/api/posts/{id}/like` | いいねを取り消す | F6-2 | 必要 |
| A15 | `GET` | `/api/users/{username}` | プロフィールを取得する | F7-1・F8-3 | 必要 |
| A16 | `GET` | `/api/users/{username}/posts` | ユーザーの投稿の一覧を取得する | F7-1 | 必要 |
| A17 | `PATCH` | `/api/me/profile` | 自分の表示名・自己紹介を変える | F7-2 | 必要 |
| A18 | `PUT` | `/api/me/avatar` | 自分のアイコンを変える | F7-2 | 必要 |
| A19 | `PUT` | `/api/users/{username}/follow` | フォローする | F8-1 | 必要 |
| A20 | `DELETE` | `/api/users/{username}/follow` | フォローを解除する | F8-2 | 必要 |
| A21 | `GET` | `/api/users/{username}/following` | フォロー中の一覧を取得する | F8-4 | 必要 |
| A22 | `GET` | `/api/users/{username}/followers` | フォロワーの一覧を取得する | F8-4 | 必要 |
| A23 | `GET` | `/api/users?q=…` | ユーザーを検索する | F9-1 | 必要 |
| A24 | `POST` | `/api/auth/refresh` | トークンを再発行する | F1-4 | 不要（リフレッシュトークンで確かめる） |

### 3.1 画面と API の対応

| 画面 | 開いたときに呼ぶ | 操作で呼ぶ |
|---|---|---|
| S1 ユーザー登録 | A4（CSRF のトークンを受け取るため） | A1 |
| S2 ログイン | A4（同上） | A2 |
| S3 タイムライン | A4、A5 | A6、A13・A14、A3（ログアウト） |
| S4 投稿詳細 | A7、A10 | A8、A9、A11、A12、A13・A14 |
| S5 プロフィール | A15、A16 | A19・A20、A13・A14 |
| S6 プロフィール編集 | A4（今の値を入れるため） | A17、A18 |
| S7 フォロー・フォロワー一覧 | A21 または A22 | A19・A20 |
| S8 ユーザー検索 | A4（ログインを確かめるため）、（検索したとき）A23 | A19・A20 |

- どの画面でも、API が `401` を返したら A24（トークンの再発行）を呼び、成功したら元の API を呼び直す。失敗したらログイン画面へ移る

---

## 4. 各 API の詳細

### A1 ユーザー登録する `POST /api/auth/signup`

```json
// 送る内容
{
  "username": "yamada",
  "displayName": "山田 太郎",
  "email": "yamada@example.com",
  "password": "8文字以上のパスワード"
}
```

- 入力のルールは [F1 ユーザー登録・ログイン](features/f1-auth.md)「4. 入力のルール」。違反なら `400`（2.1 の `fields` 付き）
- ユーザー名・メールアドレスは、大文字と小文字を区別せずに重複を確かめる。使われていれば `409`（`fields` に「すでに使われています」）
- パスワードは BCrypt でハッシュ化して保存する
- 成功したら、そのままログインした状態にして `201` と、ログイン中のユーザー（A4 と同じ形）を返す

### A2 ログインする `POST /api/auth/login`

```json
// 送る内容
{ "email": "yamada@example.com", "password": "パスワード" }
```

- 正しければ `200` と、ログイン中のユーザー（A4 と同じ形）を返す。アクセストークンとリフレッシュトークンを Cookie で渡す（5章）
- メールアドレスがない、またはパスワードが違えば `401`。どちらが違うかは教えない（`{ "error": "メールアドレスまたはパスワードが違います" }`）
- 失敗が続いたときの制限は5章

### A3 ログアウトする `POST /api/auth/logout`

- リフレッシュトークンを DB から消し、アクセストークンの番号（`jti`）を期限まで `revoked_access_tokens` に記録して、2つの Cookie を消す。`204`
- 記録したアクセストークンは、期限前でもすぐ使えなくなる（盗まれていても使えない）
- トークンの期限が切れていても `204`（画面はそのままログイン画面へ移る）

### A4 ログイン中のユーザーを取得する `GET /api/me`

```json
// 返す内容
{
  "username": "yamada",
  "displayName": "山田 太郎",
  "avatarUrl": null,
  "bio": "よろしくお願いします"
}
```

- 画面は起動したときに最初にこれを呼び、ログインしているかを確かめる。ログインしていなければ `401`（画面はログイン画面へ移る）
- ログインしていなくても、CSRF 対策のトークンの Cookie（`XSRF-TOKEN`）を渡す。これでログイン・登録の API にもトークンを付けられる

### A24 トークンを再発行する `POST /api/auth/refresh`

- Cookie のリフレッシュトークンを確かめ、新しいアクセストークンと新しいリフレッシュトークンを Cookie で渡す。`204`
- 古いリフレッシュトークンは使い切りで消す（同じものでもう一度は再発行できない）。新しいリフレッシュトークンの期限は、そのときから30分
- リフレッシュトークンがない・期限切れ・使用済み・ログアウト済みなら `401`（`{ "error": "ログインしてください" }`）と、2つの Cookie を消す
- 画面は、ほかの API が `401` を返したときにこれを呼び、成功したら元の API を呼び直す。失敗したらログイン画面へ移る

### A5 タイムラインを取得する `GET /api/posts`

```text
GET /api/posts?tab=all                「すべて」タブ
GET /api/posts?tab=following          「フォロー中」タブ（自分とフォローしている人の投稿）
GET /api/posts?tab=all&cursor=…       続き
```

- `200` と、投稿（2.4 の Post）の一覧を 2.3 の形で返す。新しい順
- `tab` を省いたときは `all`。`all`・`following` 以外なら `400`

### A6 投稿する `POST /api/posts`

`multipart/form-data` で送る。

| 項目 | 内容 |
|---|---|
| `body` | 本文（1〜280文字） |
| `images` | 画像ファイル。0〜4個。選んだ順に送る |

- 本文が空（空白・改行だけも含む）か280文字を超えたら `400`
- 画像は [F4 画像投稿](features/f4-image.md) のルールで確かめる。5個以上、または形式が違えば `400`、1枚5MBを超えたら `413`
  - 5個以上のときの文言は「画像は4枚までです」。形式違い（空のファイルも）と 5MB 超は「JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください」
  - 本文と画像を全部確かめてから保存を始める（ルール違反なら何も保存しない）
- 形式はファイルの中身（先頭のバイト）で確かめ、拡張子は信用しない
- posts を保存 → 画像を S3 に保存 → post_images を保存、の順に行う。途中で失敗したら、データベースは取り消し、S3 に保存した画像も消す
- 成功したら `201` と、作った投稿（Post）を返す

### A7 投稿を1件取得する `GET /api/posts/{id}`

- `200` と投稿（Post）を返す
- 投稿がなければ `404`（`{ "error": "この投稿は削除されました" }`。画面はこの文をそのまま出す）

### A8 投稿の本文を編集する `PATCH /api/posts/{id}`

```json
// 送る内容
{ "body": "新しい本文" }
```

- 変えられるのは本文だけ。画像は変えられない（送っても無視せず `400` にする）
- 自分の投稿でなければ `403`、投稿がなければ `404`、本文のルール違反なら `400`
- 本文が今と同じなら、何も変えずに `200` と今の投稿を返す（`editedAt` も変えない）
- 変えたら `edited_at` と `updated_at` を今の日時にし、`200` と変えたあとの投稿を返す

### A9 投稿を削除する `DELETE /api/posts/{id}`

- 自分の投稿でなければ `403`、投稿がなければ `404`
- 投稿と、その画像・コメント・いいねをまとめて削除し、S3 の画像も消す。成功したら `204`
- S3 の画像の削除に失敗しても、投稿の削除は取り消さない（画像はだれからも見えなくなるため）。失敗はログに残す

### A10 コメントの一覧を取得する `GET /api/posts/{id}/comments`

- `200` と、コメント（2.4 の Comment）の一覧を 2.3 の形で返す。**古い順**
- 投稿がなければ `404`

### A11 コメントする `POST /api/posts/{id}/comments`

```json
// 送る内容
{ "body": "いいですね！" }
```

- 本文のルールは投稿と同じ（1〜280文字）。違反なら `400`、投稿がなければ `404`
- 成功したら `201` と、作ったコメント（Comment）を返す

### A12 コメントを削除する `DELETE /api/comments/{id}`

- 自分のコメントでなければ `403`（投稿者でも他人のコメントは消せない）、コメントがなければ `404`
- 成功したら `204`

### A13 いいねする `PUT /api/posts/{id}/like`
### A14 いいねを取り消す `DELETE /api/posts/{id}/like`

```json
// 返す内容（どちらも）
{ "likeCount": 13, "likedByMe": true }
```

- どちらも `200` と、変えたあとのいいね数と状態を返す
- **何度呼んでも結果が同じ**になるようにする。すでにいいね済みで A13 を呼んでも、いいねしていないのに A14 を呼んでも、エラーにせず今の状態を返す（連打や通信の再送で数がずれないようにする）
- 投稿がなければ `404`

### A15 プロフィールを取得する `GET /api/users/{username}`

- `200` と、ユーザー（2.4 の UserProfile）を返す
- `username` は大文字と小文字を区別しない。ユーザーがいなければ `404`（`{ "error": "このユーザーは見つかりませんでした" }`）

### A16 ユーザーの投稿の一覧を取得する `GET /api/users/{username}/posts`

- `200` と、投稿（Post）の一覧を 2.3 の形で返す。新しい順
- ユーザーがいなければ `404`

### A17 自分の表示名・自己紹介を変える `PATCH /api/me/profile`

```json
// 送る内容（変える項目だけ送る）
{ "displayName": "山田 太郎", "bio": "よろしくお願いします" }
```

- 表示名は1〜50文字、自己紹介は0〜160文字。違反なら `400`（`fields` 付き）
- 成功したら `200` と、変えたあとのユーザー（A4 と同じ形）を返す

### A18 自分のアイコンを変える `PUT /api/me/avatar`

`multipart/form-data` で、項目 `image` に画像ファイルを1つ送る。

- 画像のルールは投稿の画像と同じ（形式違いは `400`、5MB 超は `413`）
  - 文言は投稿の画像と同じ「JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください」。`image` を送らなかったときも同じ文言で `400`
  - 保存先のキーは、変えるたびに新しいランダムな文字列にする（同じ名前を使い回すと、ブラウザが古い画像を出し続けることがあるため）
  - 新しい画像の保存や users の書き換えに失敗したら、新しい画像を S3 から消し、古いアイコンはそのまま残す。古い画像は、users を書き換え終わってから消す（消せなくてもアイコンの変更は取り消さず、ログに残す）
  - 成功したら `200` と、変えたあとのユーザー（A4 と同じ形。`avatarUrl` は署名付き URL）を返す
- 新しい画像を S3 に保存してから users を書き換え、古い画像を S3 から消す
- 成功したら `200` と、変えたあとのユーザー（A4 と同じ形）を返す

### A19 フォローする `PUT /api/users/{username}/follow`
### A20 フォローを解除する `DELETE /api/users/{username}/follow`

```json
// 返す内容（どちらも）
{ "followedByMe": true, "followerCount": 35 }
```

- どちらも `200` と、変えたあとの状態と相手のフォロワー数を返す
- いいねと同じく、**何度呼んでも結果が同じ**になるようにする
- 自分自身を指定したら `400`、ユーザーがいなければ `404`

### A21 フォロー中の一覧を取得する `GET /api/users/{username}/following`
### A22 フォロワーの一覧を取得する `GET /api/users/{username}/followers`

- `200` と、ユーザー（2.4 の UserSummary）の一覧を 2.3 の形で返す。新しくフォローした順
- ユーザーがいなければ `404`

### A23 ユーザーを検索する `GET /api/users?q=…`

```text
GET /api/users?q=yama          1ページ目（20件）
GET /api/users?q=yama&page=2   2ページ目
```

- `200` と、次の形で返す

```json
{ "items": [ /* UserSummary が20件まで */ ], "nextPage": 2 }
```

- 探し方は [F9 ユーザー検索](features/f9-user-search.md)「4. 検索のルール」（ユーザー名の部分一致、大文字と小文字は区別しない、先頭の `@` は取り除く）
- 並び順は、ユーザー名が完全に一致する人が先頭、残りはユーザー名の順。日時の順ではないので、続きは `page` で読む（ユーザーはあまり増減しないので、ずれは問題になりにくい）
- `q` が空、または `@` を除いて15文字を超えたら `400`

---

## 5. ログインの仕組み

Spring Security と jjwt（JWT を作る・確かめるライブラリ）を使う（[要件定義書](requirements.md)「13.1 決めたこと」Q1・Q4）。トークンは2つ使い、どちらも **HttpOnly の Cookie** で渡す（画面の JavaScript からは読めないので、XSS があってもトークンを盗まれない）。

| トークン | 中身 | 期限 | Cookie | サーバー側の記録 |
|---|---|---|---|---|
| アクセストークン | JWT（ユーザーの id・トークンの番号 `jti`・期限）。HS256 で署名する | **5分** | `ACCESS_TOKEN`（`Path=/api`） | 記録しない。署名と期限を確かめる。ログアウトしたものだけ `revoked_access_tokens` に記録する |
| リフレッシュトークン | ランダムな UUID | **30分**（再発行のたびに作り直し、期限も延びる） | `REFRESH_TOKEN`（`Path=/api/auth`。再発行とログアウトにだけ送る） | `refresh_tokens` に SHA-256 のハッシュで保存する |

```mermaid
sequenceDiagram
  participant B as ブラウザ
  participant S as Spring Boot
  participant D as PostgreSQL
  B->>S: GET /api/me
  S-->>B: 401 ＋ Cookie（XSRF-TOKEN）
  B->>S: POST /api/auth/login（メールアドレス・パスワード、X-XSRF-TOKEN）
  S->>D: ユーザーを探し、パスワードのハッシュと照らし合わせる
  S->>D: リフレッシュトークン（のハッシュ）を保存
  S-->>B: 200 ＋ Cookie（ACCESS_TOKEN・REFRESH_TOKEN・新しい XSRF-TOKEN）
  B->>S: GET /api/posts（Cookie が自動で付く）
  S->>S: アクセストークンの署名と期限を確かめる
  S->>D: ログアウト済みのトークンでないかを確かめる
  S-->>B: 200 ＋ タイムライン
  Note over B,S: 5分たってアクセストークンが切れたら
  B->>S: GET /api/posts
  S-->>B: 401
  B->>S: POST /api/auth/refresh（REFRESH_TOKEN）
  S->>D: リフレッシュトークンを確かめて消し、新しいものを保存
  S-->>B: 204 ＋ Cookie（新しい ACCESS_TOKEN・REFRESH_TOKEN）
  B->>S: GET /api/posts（呼び直す）
```

- **30分操作がなければログアウト（Q4）**：画面が API を使っているあいだは、5分ごとに再発行が起き、リフレッシュトークンの期限が30分後に延びる。30分使わなければリフレッシュトークンが切れて再発行できず、ログアウトした状態になる
- **ログアウト（A3）**：リフレッシュトークンを消し、アクセストークンの番号を期限（最大5分）まで記録して断る。ログアウト前にトークンを盗まれていても、どちらもすぐ使えなくなる
- 期限が過ぎた `refresh_tokens`・`revoked_access_tokens` の行は、10分ごとに消す（期限が過ぎたトークンは、行がなくても使えない）
- 署名の鍵は環境変数 `JWT_SECRET`（1.5）で渡す。鍵を変えると、それまでのアクセストークンはすべて使えなくなる（リフレッシュトークンで再発行できる）
- サーバーにログイン状態（HTTP セッション）は作らない。コンテナを2台以上にしても、鍵と DB が同じなら、どのコンテナでも同じように確かめられる

### 5.1 トークンの Cookie

`ACCESS_TOKEN`・`REFRESH_TOKEN` の両方に、次の設定を付ける。

| 設定 | 値 | 理由 |
|---|---|---|
| `HttpOnly` | あり | 画面の JavaScript から読めないようにする（XSS でトークンを盗まれない） |
| `Secure` | HTTPS で受けたときだけ付ける | HTTPS のときだけ送る。ALB からの `X-Forwarded-Proto` で判断する。開発中の http://localhost では付かない。（2027-01-01 追記）公開の構成では CloudFront と ALB のあいだが HTTP になるので、本番では環境変数 `FORWARDED_PROTO_HEADER` で `CloudFront-Forwarded-Proto` を見るようにする（[インフラ構成書](infra.md)「11. アプリ側で必要な変更」） |
| `SameSite` | `Lax` | 他のサイトから API を呼ばれても Cookie を送らない |
| `Max-Age` | **付けない** | ブラウザを閉じると Cookie が消え、ログアウトした状態になる（Q4） |

- トークンが Cookie で自動で送られるので、CSRF 対策（5.2）が必要になる
- 画面はトークンを自分で保存しない（localStorage などに置かない）。`Authorization` ヘッダーも使わない。ログイン中のユーザーの情報は A4 で取る

### 5.2 CSRF 対策

- 他のサイトから勝手に操作させる攻撃（CSRF）を防ぐため、Spring Security の CSRF 対策を有効にする
- トークンは Cookie（`XSRF-TOKEN`、画面から読める）で渡し、画面は `GET` 以外の API を呼ぶときに、その値をヘッダー `X-XSRF-TOKEN` に付けて送る
- ログイン・登録も対象にする（他のサイトから、攻撃者のアカウントで勝手にログインさせる攻撃を防ぐ）
- ログイン・登録に成功したら、CSRF 対策のトークンを作り直す（ログイン前のトークンを使い回させない）。それ以外のときは作り直さない
- トークンがない・正しくないときは `403`（`{ "error": "画面を読み込み直してください" }`）

### 5.3 ログインの失敗が続いたとき（案）

[F1](features/f1-auth.md)「7. 未決事項」の案。

- 同じメールアドレスで**5回続けて**失敗したら、**15分間**そのメールアドレスではログインできないようにし、`429`（`{ "error": "ログインの失敗が続いたため、しばらくしてからお試しください" }`）を返す
- 成功したら失敗の回数を0に戻す
- メールアドレスが登録されていなくても同じ動きにする（登録されているかを探られないようにする）

---

## 6. 画像の扱い

| 項目 | 内容 |
|---|---|
| 受け取る大きさ | 1ファイル5MBまで、1回の送信で合計21MBまで（`spring.servlet.multipart.max-file-size=5MB`・`max-request-size=21MB`） |
| 形式の確認 | ファイルの先頭のバイトで JPEG・PNG・GIF・WebP かを確かめる |
| 保存先のキー | 投稿：`posts/{投稿ID}/{連番}.{拡張子}`、アイコン：`avatars/{ユーザー名ではなくユーザーID}/{ランダムな文字列}.{拡張子}` |
| 表示用の URL | API が返すたびに、署名付き URL を作る。**有効期限は1時間**（案。[F4](features/f4-image.md)「7. 未決事項」。2026-12-26 に1時間で決定） |
| 縮小 | しない（案）。保存した画像をそのまま返す |

- 署名付き URL は、画面を開いたままにすると1時間で見られなくなる。読み込み直すと新しい URL になる
