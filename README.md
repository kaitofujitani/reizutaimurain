# reizutaimurain（仮）

X（旧 Twitter）のような、テキスト中心のタイムライン型 SNS です。**インプレッション数（表示回数）を表示せず、リツイート機能も作らない**ことで、数字を気にせず、文章と会話（コメント・いいね）に集中できる SNS を目指しています。

Web アプリの作り方を学ぶための題材として、画面（React）とサーバー（Spring Boot）を分けた構成で作ります。複数のユーザーが同時に使う前提で設計しています。

<!-- 画面ができたら、スクリーンショットを docs/images/ に置いてここに載せる -->

- 要件と設計の資料: [docs/](docs/README.md)

## 主な機能

| No. | 機能 | 内容 |
|---|---|---|
| F1 | ユーザー登録・ログイン | メールアドレスとパスワードで登録・ログインする。ブラウザを閉じるとログアウトする |
| F2 | タイムライン | 「すべて」（全ユーザー）と「フォロー中」（自分とフォローしている人）の2つのタブで、投稿を新しい順に表示する |
| F3 | 投稿 | 280文字までの文章を投稿する。自分の投稿は本文の編集と削除ができる。編集すると「（編集済み）」と表示する |
| F4 | 画像投稿 | 1つの投稿に画像を4枚まで付ける（JPEG・PNG・GIF・WebP、1枚5MBまで） |
| F5 | コメント | 投稿にコメントする（280文字まで）。だれの投稿にもコメントできる |
| F6 | いいね | 投稿にいいねする・取り消す。いいね数とコメント数を表示する |
| F7 | プロフィール | アイコン・表示名・自己紹介、フォロー数・フォロワー数、その人の投稿を表示する |
| F8 | フォロー | ほかのユーザーをフォローする・解除する。フォロー中・フォロワーの一覧を見る |
| F9 | ユーザー検索 | ユーザー名の一部でユーザーを探し、結果からフォローする |

フォローしたい人は、ユーザー検索のほか、投稿やコメントの名前からプロフィールを開いて見つけることもできます。

### あえて作らないもの

| 機能 | 理由 |
|---|---|
| インプレッション数の表示 | 数字を気にせず投稿できるようにするため（数えもしない） |
| リツイート・引用 | 文章と会話に集中できるようにするため |

ほかに作らないもの（通知・DM・投稿の検索など）と、各機能の細かい決まりは [要件定義書](docs/requirements.md) と [機能一覧](docs/features.md)（機能ごとの機能定義書へのリンクあり）を参照してください。

## 今の状態

| 工程 | 状態 |
|---|---|
| 要件定義 | 完了（[要件定義書](docs/requirements.md) 版数 1.1） |
| 設計 | 画面・データベース・技術・インフラ・API の設計まで完了 |
| プロトタイプ | 完了。HTML・CSS・JavaScript だけで、全8画面と F1〜F9 の動きを確かめられる（[mock/](mock/index.html)） |
| 開発 | 進行中。バックエンドのユーザー登録・ログイン（F1）ができた。画面はこれから |
| 公開 | これから（AWS に公開する予定） |

## 使う技術

| 区分 | 技術 |
|---|---|
| フロントエンド（画面） | React 19 + TypeScript 5.9 + Vite 7 + Material UI 7（React Router） |
| バックエンド（サーバー） | Java 25 + Spring Boot 4.0（Spring Security・Spring Session JDBC・MyBatis・Flyway）+ Gradle |
| データベース | PostgreSQL 17（開発は Docker、本番は AWS RDS） |
| 画像の保存先 | AWS S3（開発は S3 と同じ使い方ができる MinIO を Docker で動かす） |
| インフラ | AWS（EC2 + RDS + ALB + S3）+ Terraform |
| 開発ツール | Node.js・npm・Git・GitHub |

ログインは Spring Security のセッション方式です。技術を選んだ理由・比べた候補・バージョンの決め方は [技術スタック選定書](docs/tech-stack.md) にまとめています。バージョンを上げたときは、同じ資料の「3.4 使うバージョン」の表を直してください。

## 構成図

```mermaid
flowchart LR
  U[ブラウザ] -- HTTPS --> L[ALB]
  L --> S[EC2<br>Spring Boot + React の画面]
  S --> D[(RDS<br>PostgreSQL)]
  S --> I[(S3<br>画像)]
```

ビルドした React の画面は Spring Boot に含め、同じサーバーから画面と API を返します。画像は S3 に保存し、表示するときは期限付きの URL（署名付き URL）を発行します。AWS の構成の詳細は [インフラ構成書](docs/infra.md) を参照してください。

## フォルダ構成

```
.
├── mock/          プロトタイプ（HTML・CSS・JavaScript だけで動く画面の見本）
├── frontend/      画面（React + TypeScript + Vite）※これから作る
├── backend/       サーバー（Java + Spring Boot）と開発用 DB の設定（compose.yaml）
├── infra/         AWS の環境を作る Terraform ※これから作る
├── docs/          要件定義書・設計資料
│   └── features/  機能ごとの機能定義書（F1〜F9）
├── .claude/       Claude Code の設定・フック・スキル
└── .github/       Issue・PR のテンプレート、CI（GitHub Actions）
```

## 動かし方

### プロトタイプ

サーバーは要りません。`mock/index.html` をブラウザで開くだけで動きます。

```sh
open mock/index.html
```

- 見本のアカウント：`yamada@example.com` / `password123`（`sato`・`suzuki`・`koyama`・`yamamoto` も同じパスワード）。新しくユーザー登録もできます
- 投稿・いいね・フォローなどのデータは、このブラウザの中（localStorage）にだけ保存されます。画面の一番下の「見本のデータに戻す」で最初の状態に戻せます
- 本番と同じく、ブラウザを閉じるか30分操作しないとログアウトします

### 本番のアプリ（バックエンド）

今はバックエンドの、ユーザー登録・ログイン（F1）の API だけができています。画面はまだありません。

必要なもの：Java 25、Docker Desktop。

```sh
cd backend
docker compose up -d --wait   # 開発用の PostgreSQL（5432）を起動
./gradlew bootRun             # サーバー（8080）を起動。テーブルは Flyway が作る
```

- 動いているかは `curl -i localhost:8080/api/me` で確かめます（ログインしていないので `401` が返れば正常）
- テストは `./gradlew test` です。本物の PostgreSQL を Docker で動かしてテストするので、Docker Desktop を起動しておいてください
- DB の接続先は環境変数 `DB_URL`・`DB_USERNAME`・`DB_PASSWORD` で変えられます。未設定なら開発用の DB につなぎます
- 使える API は [API設計書](docs/api.md) の A1〜A4 です

ポートは次のように固定しています。

| 対象 | ポート |
|---|---|
| 画面（Vite） | 5173 |
| サーバー（Spring Boot） | 8080 |
| データベース（PostgreSQL・Docker） | 5432 |

使われていても別のポートでは起動しません（画面からサーバーへの転送がずれるため）。使われているときは、使っているプロセスを確かめて止めてから起動します。

## 資料

まず [要件定義書](docs/requirements.md) を読み、詳しいところは次の資料で確認してください（一覧は [docs/README.md](docs/README.md)）。

| 資料 | 内容 |
|---|---|
| [要件定義書](docs/requirements.md) | 目的・背景、機能と画面の概要、非機能要件、対象外、受け入れ基準、決めたこと |
| [機能一覧](docs/features.md) | 機能一覧（F1〜F9）、機能と画面の対応、利用シナリオ |
| [機能定義書](docs/features/) | 機能ごとの処理の流れ・入力のルール・決まりごと |
| [画面設計書](docs/screens.md) | 画面一覧（S1〜S8）、画面の移り変わり、画面イメージ、エラー時の表示 |
| [データベース設計書](docs/database.md) | ER図、テーブル定義、タイムライン・検索の取り出し方 |
| [技術スタック選定書](docs/tech-stack.md) | 使う技術と選んだ理由、比べた候補 |
| [インフラ構成書](docs/infra.md) | AWS の構成図、ネットワーク、主な設定、費用の注意 |
| [API設計書](docs/api.md) | API の一覧と詳細、ログインの仕組み、環境変数、フォルダ構成 |

## 開発の進め方

作業は必ず「Issue → ブランチ → PR → マージ」の順で進めます。`main` への直接の commit・push はできません。

1. `gh issue create` で Issue を作る（ラベルは `enhancement`・`bug`・`documentation`）
2. 最新の `main` から `<type>/#<Issue番号>-<説明>` のブランチを切る（例: `feature/#12-add-login`）
3. コミットは `<type>: <説明>` の形で書く（例: `feat: ログイン機能を追加`）
4. PR の本文に `Closes #<Issue番号>` を書き、確認を受けてからマージする

機能を足したり変えたりするときは、先に要件定義書と機能定義書を直し、資料と実装が食い違わないようにします。細かいルールは [CLAUDE.md](CLAUDE.md) の「Git 運用ルール」にあります。
