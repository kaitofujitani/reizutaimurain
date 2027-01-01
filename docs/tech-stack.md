# 技術スタック選定書：reizutaimurain（仮）

| 項目 | 内容 |
|---|---|
| 関連資料 | [要件定義書](requirements.md)（「9. システム構成の概要」） |
| 更新日 | 2027-01-01 |

**まとめ**

| 区分 | 主な技術 |
|---|---|
| フロントエンド | React 19 + TypeScript 7.0 + Vite 8 + Material UI 7 |
| バックエンド | Java 25 + Spring Boot 4.1 + Gradle |
| データベース | PostgreSQL 18 |
| インフラ | AWS（ECS Fargate + RDS + ALB + S3 + CloudFront）+ Terraform |

## 1. 選ぶときの前提と、重視したこと

### 1.1 決まっていること

- 画面とサーバーを分けて作る
- 画面は React、サーバーは Spring Boot、データベースは PostgreSQL を使う（学習の題材として決めたもの）

### 1.2 そのほかを選ぶときに重視したこと

| 観点 | 理由 |
|---|---|
| 学習の役に立つ | 実際の開発でよく使われ、調べたときに情報が多いものを選ぶ |
| 標準的な書き方に沿える | 公式が勧める作り方・ツールを使い、独自の工夫を増やさない |
| 費用を抑えられる | 学習用なので、無料か少ない費用で動かせるものを選ぶ |

## 2. 全体構成

```mermaid
flowchart LR
  B[ブラウザ] --> F[React + TypeScript<br>画面]
  F -- JSON / HTTPS --> S[Spring Boot<br>REST API]
  S --> D[(PostgreSQL)]
  S --> I[(AWS S3<br>画像)]
```

- 画面は API から受け取った JSON を表示し、データの保存はすべてサーバーが行う
- 画像はサーバーを通して S3 に保存し、データベースには S3 上のファイル名（オブジェクトキー）だけを持つ

## 3. 選定結果

### 3.1 画面（フロントエンド）

| 使うもの | 役割 | 選んだ理由 |
|---|---|---|
| React | 画面を作る | 決まっていること（1.1） |
| TypeScript | 型のある JavaScript | API から受け取るデータの形を型で決めておけ、書き間違いを早く見つけられる |
| Vite | 開発用サーバー・ビルド | React の公式ドキュメントで紹介されている作り方の1つで、起動と再読み込みが速い |
| React Router | 画面の切り替え（URL と画面の対応） | React で URL ごとに画面を分けるときの定番 |
| Material UI（MUI） | 画面の部品（ボタン・入力欄・タブ・ダイアログなど） | React 向けの部品集として利用者と情報が多い。タブ・確認ダイアログ・入力欄のエラー表示など、この画面で使う部品がそろっていて、キーボード操作や読み上げへの配慮も入っている |

### 3.2 サーバー（バックエンド）

| 使うもの | 役割 | 選んだ理由 |
|---|---|---|
| Java | プログラミング言語 | Spring Boot で使う標準の言語 |
| Spring Boot | Web API を作る | 決まっていること（1.1） |
| Spring Security | ログイン・権限の確認 | Spring Boot の標準の認証の仕組み。パスワードのハッシュ化（BCrypt）と CSRF 対策も用意されている |
| jjwt | アクセストークン（JWT）を作る・確かめる | Java で JWT を扱うときによく使われるライブラリ。JSON の読み書きには jjwt-jackson を使う（Jackson 2。Spring Boot 4 が版を管理している） |
| MyBatis | データベースの読み書き | SQL を XML ファイルに自分で書き、結果を Java のクラスに詰める。タイムライン・検索など SQL が中心になる処理を、書いた SQL のまま確かめられ、SQL の学習にもなる |
| Flyway | テーブルの作成・変更の管理 | テーブルの変更を SQL ファイルで順番に残せ、どの環境でも同じ形のデータベースを作れる |
| AWS SDK for Java | S3 への画像の保存 | AWS 公式のライブラリ |
| springdoc-openapi | API 仕様書の自動生成（Swagger UI）。2026-12-28 追記 | Spring Boot で OpenAPI の仕様書を作るときの定番。Controller の注釈から作るので、コードと仕様書がずれない（[API設計書](api.md)「1.6」） |
| Gradle | ビルド | Spring Initializr（Spring Boot のひな形を作る公式ツール）で選べる。Maven でもよい |

### 3.3 データベース・画像の保存先・管理

| 使うもの | 役割 | 選んだ理由 |
|---|---|---|
| PostgreSQL | データベース | 決まっていること（1.1）。大文字と小文字を区別しない検索（`ILIKE`）や、部分一致を速くする拡張（`pg_trgm`）があり、ユーザー検索に向いている |
| AWS S3 | 画像の保存 | 画像をサーバーのディスクに置くと、サーバーを作り直したときに消えてしまう。S3 なら画像をサーバーと切り離して保存できる |
| Docker | 開発用の PostgreSQL と MinIO（→ RustFS）を動かす | 自分の PC に直接入れずに、決まったバージョンのデータベースをすぐ用意できる |
| MinIO | 開発中の S3 の代わり | S3 と同じ使い方ができる。開発中に AWS の費用がかからず、本物のバケットを汚さない。接続先は環境変数で切り替える（[API設計書](api.md)「1.5 環境変数」） |
| RustFS | 開発中の S3 の代わり（2026-12-22 に MinIO から変えた） | MinIO の Docker イメージが Docker Hub から消えて手に入らなくなったため。MinIO と同じく S3 と同じ使い方ができ、Docker で動き、Mac（arm64）にも対応している |
| k6 | パフォーマンステスト（負荷試験）。2026-12-30 追記 | 画面と同じ TypeScript で書け、合格基準の判定・HTML のレポート・ブラウザでの測定が k6 だけでそろう。同じ種類のツールの中で GitHub のスター数が最も多く、保守する人が情報を探しやすい（[テスト計画書](testing.md)「6. パフォーマンステスト」） |
| Playwright | E2E テスト（ブラウザの自動操作）。2026-12-31 追記 | 画面と同じ TypeScript で書ける。Chrome と Safari の両方の系統のブラウザを動かせるので、対応するブラウザ（要件定義書 5.1）を確かめられる（[テスト計画書](testing.md)「7. E2E テスト」） |
| Checkstyle・SpotBugs | サーバーのコードの静的解析。2026-12-31 追記 | 書き方の乱れは Checkstyle、不具合になりやすいコードは SpotBugs と、見つけるものが違うので両方使う。どちらも Gradle から動かせ、`./gradlew build` と CI で毎回確かめられる |
| GitHub | ソースコードの管理 | Issue → PR の流れで作業を管理する |
| Terraform | AWS の環境を作る・変える | AWS の構成（[インフラ構成書](infra.md)）をコードで書いて残せる。同じ環境を何度でも作り直せ、使わない期間は環境ごと消して費用を抑えやすい |
| ECS Fargate | 公開したサーバー（Spring Boot）を動かす。2027-01-01 追記 | Docker のイメージを渡すだけで動き、サーバーの OS の更新や保守がいらない。止まったら自動で起動し直す |
| Spring Boot Actuator | ヘルスチェック（`/actuator/health`）。2027-01-01 追記 | Spring Boot 標準の仕組みで、設定だけで使える。ほかの管理用のページは出さない |
| CloudFront | 公開したアプリの入口と、画面の配信。2027-01-01 追記 | 独自ドメインがなくても HTTPS が使える。画面（S3）と API（ALB）を同じドメインにまとめられるので、ログインの Cookie を今の作りのまま使える |

### 3.4 使うバージョン

参考にしているタスク管理アプリ（同じ講義で作ったもの）で実際に動いている版にそろえる（2026-12-15）。設定や書き方をそのまま見比べられ、つまずきにくい。細かい番号（`19.x` の `x`）は、そのとき実際に使っている版を書く。バージョンを上げたときは、この表だけを直す。

| 区分 | 使うもの | バージョン |
|---|---|---|
| 画面 | React | 19 |
| 画面 | TypeScript | 7.0（予定。標準の lint の ESLint〈typescript-eslint〉がまだ 7 に対応していないため、タスク管理アプリと同じく oxlint を使う） |
| 画面 | Vite | 8 |
| 画面 | React Router | 8 |
| 画面 | Material UI | 7（7.3。`frontend/package.json`） |
| 画面 | Node.js | 26（長期サポート版。`frontend/.nvmrc`。CI も同じ版を使う） |
| サーバー | Java | 25（長期サポート版） |
| サーバー | Spring Boot | 4.1（4.1.2。`backend/build.gradle`） |
| サーバー | Gradle | Spring Boot 4.1 のひな形（Spring Initializr）が使う版（9.9。Groovy の書き方） |
| サーバー | jjwt | 0.13 |
| サーバー | AWS SDK for Java | 2（2.61.5。S3 の読み書きと署名付き URL。`aws login` の鍵を読む `signin` も入れる。`backend/build.gradle`） |
| サーバー | springdoc-openapi | 3.2（3.2.0。Spring Boot 4.1.2 向けの版。最新の 3.3 は Spring Boot 4.2 向けなので使わない。`backend/build.gradle`） |
| 開発 | Checkstyle | 14.6（14.6.0。`backend/build.gradle`） |
| 開発 | SpotBugs | 4.10（4.10.5。Gradle のプラグインは 6.5.15。`backend/build.gradle`） |
| 開発 | RustFS | 1.1（1.1.0。`backend/compose.yaml`） |
| 開発 | k6 | 2.4（2.4.0。Homebrew で入れる） |
| 開発 | Playwright | 1.66（`e2e/package.json`） |
| データベース | PostgreSQL | 18（開発の Docker・テストの Testcontainers・本番の RDS でそろえる） |
| AWS | Terraform | 1.17（1.17.3。AWS プロバイダーは 6.75。`infra/versions.tf`・`infra/.terraform.lock.hcl`） |

## 4. 比べたもの

| 項目 | 選んだもの | 比べた候補 | 選ばなかった理由 |
|---|---|---|---|
| 画像の保存先 | AWS S3 | サーバーのフォルダに保存 | 手軽だが、サーバーを作り直したり台数を増やしたりすると画像が消える・見えなくなる |
| 画面の言語 | TypeScript | JavaScript | 型がないと、API のデータの形の食い違いに実行するまで気づけない |
| 画面の作り方 | Vite + React | Next.js | サーバーは Spring Boot で作るため、Next.js のサーバー側の機能は使わない。構成が複雑になる |
| データベースの読み書き | MyBatis | Spring Data JPA、jOOQ | JPA は SQL が隠れ、実際に流れる SQL がわかりにくい。jOOQ は SQL を Java のコードで組み立てるため、コードの生成など準備が増える |
| テーブルの管理 | Flyway | Spring Boot の SQL ファイルの自動実行（`schema.sql`） | 変更の履歴が残らず、すでにあるテーブルを順番に変えていけない |
| 画面の部品 | Material UI | 部品を自分で作る（CSS のみ）、Tailwind CSS | 部品を一から作ると、タブ・ダイアログ・キーボード操作への配慮などに手間がかかる |
| AWS の環境の作り方 | Terraform | AWS のコンソールで手作業 | 手作業は手順が残らず、作り直すときに同じ設定を再現しにくい |
| サーバーを動かす場所 | ECS Fargate | EC2 | はじめは EC2 に決めていた（2026-12-14）。OS の更新や保守を自分で行う必要があり、講義の課題の構成とも違うため変えた（2027-01-01） |
| 画面の配信 | S3 + CloudFront | Spring Boot に含めて同じサーバーから返す | はじめはこの形に決めていた（2026-12-14）。画面だけを直したときもサーバーの入れ替えが必要になる。見送っていた理由（Cookie の扱い）は、CloudFront で同じドメインにまとめて解決できる（2027-01-01） |
| ログインの方式 | JWT（HttpOnly の Cookie） | セッション方式、JWT を localStorage に置く | セッション方式は講義の作り方と離れる。localStorage に置くと XSS でトークンを盗まれやすい。JWT の弱点（ログアウトしてもトークンが期限まで使える）は、ログアウトしたトークンを DB に記録して補う |
| パフォーマンステスト | k6 | Gatling、JMeter、Locust、Artillery | Gatling は Java で書けるが、テストは外から HTTP で呼ぶだけなので、サーバーと言語をそろえる利点は小さい。JMeter は設定が XML で、PR で差分を読みにくい。Locust は Python で、使う言語が増える。Artillery は k6 と近いが、利用者の多さで k6 を選んだ。GitHub のスター数は k6 約32,700・Locust 約28,400・JMeter 約9,600・Artillery 約9,100・Gatling 約7,000（2026-12-30。関心の高さの目安で、実際の利用数ではない） |
| E2E テスト | Playwright | Cypress、Selenium | Cypress は Safari 系（WebKit）への対応が試験的で、2人のユーザーを別々のブラウザで同時に動かすテストが書きにくい。Selenium は待ち合わせや結果の記録を自分で用意することが多い |

## 5. 決めたこと

| 項目 | 決めたこと |
|---|---|
| データベースの読み書き | **MyBatis**（Spring Data JPA・jOOQ は使わない） |
| ログインの方式 | **JWT**（Spring Security＋jjwt 0.13）。アクセストークン（5分）とリフレッシュトークン（30分）を HttpOnly の Cookie で渡す。ブラウザを閉じたら・30分操作がなければログアウトする（[要件定義書](requirements.md)「13.1 決めたこと」Q1・Q4。仕組みは [API設計書](api.md)「5. ログインの仕組み」） |
| サーバーの置き場所 | **AWS**（CloudFront・S3・ALB・ECS Fargate・RDS）。構成は [インフラ構成書](infra.md)（Q3） |
| AWS の環境を作る方法 | **Terraform**（Q6） |

## 6. 気をつけること

- **AWS の費用**：S3 は保存した量と通信量で料金がかかる。画像の枚数・大きさに上限を設け（[F4 画像投稿](features/f4-image.md)）、AWS の請求アラートを設定する
- **秘密の値**：AWS のアクセスキーやデータベースのパスワードは、ソースコードに書かず環境変数で渡す。GitHub に上げない
- **S3 の公開範囲**：S3 のバケットはインターネットに公開しない。画像を見せるときは、期限付きの URL（署名付き URL）を API で発行する
