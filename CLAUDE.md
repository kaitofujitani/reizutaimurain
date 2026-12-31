# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 概要

reizutaimurain（仮）は、学習用に作る X / Twitter のようなテキスト中心のタイムライン型 SNS。複数ユーザーが使う前提で、投稿・コメント・いいね・画像投稿・フォロー・ユーザー検索を備え、インプレッション数の表示とリツイート機能はあえて作らない。技術は React + TypeScript（画面）・Spring Boot + Java（API）・PostgreSQL（DB）・AWS S3（画像保存）で、画面とサーバーを分ける。

要件は [docs/requirements.md](docs/requirements.md) にまとめ、詳細は docs/ 内の別の資料に分けてある（一覧は [docs/README.md](docs/README.md)）。機能を足すときは、まず要件定義書と関係する資料に食い違わないかを確認し、変更したら該当する資料も更新する。

## 実行・確認

バックエンドのコマンドは `backend/`、画面のコマンドは `frontend/` で実行する。

| やること | コマンド |
|---|---|
| 開発用の DB を起動 | `docker compose up -d --wait`（Docker Desktop が動いていること）。S3 の代わりの RustFS（9000、コンテナ `reizutaimurain-s3-1`、ボリューム `reizutaimurain_s3-data`）も一緒に起動する。コンテナは `reizutaimurain-db-1`、データはボリューム `reizutaimurain_db-data`（`compose.yaml` の `name` で、同じく `backend/` を持つほかのプロジェクトと名前がぶつからないようにしている） |
| サーバーを起動（8080） | `./gradlew bootRun`。起動の確認は `curl localhost:8080/api/me` が `401` を返すこと |
| テスト | `./gradlew test`（Testcontainers が PostgreSQL 18 を Docker で動かす。Docker が必要） |
| 静的解析 | `./gradlew checkstyleMain checkstyleTest spotbugsMain`（Docker は不要）。Checkstyle（書き方。`config/checkstyle/checkstyle.xml`）と SpotBugs（不具合になりやすいコード。見ない規則と理由は `config/spotbugs/exclude.xml`）。指摘が1つでもあれば失敗する |
| 静的解析・テスト・ビルド | `./gradlew build`（CI の `.github/workflows/backend.yml` と同じ） |
| 画面を起動（5173） | `frontend/` で `npm run dev`。`/api` は Vite が 8080 に転送する（`vite.config.ts`） |
| 画面の lint・テスト・ビルド | `frontend/` で `npm run lint`（oxlint）・`npm test`（Vitest）・`npm run build`（CI の `.github/workflows/frontend.yml` と同じ） |
| E2E テスト（Playwright） | リポジトリの一番上で `./e2e/run.sh`（約1分。引数は `playwright test` に渡る）。PR では CI（`.github/workflows/e2e.yml`）も同じものを、ブラウザごとに分けて動かす。Docker のプロジェクト `reizutaimurain-e2e` に使い捨ての DB・RustFS を作って消すので、開発用のデータは変わらない。5173・8080・5432・9000 が空いていること（`free-ports.sh --stop`）。型の確認は `e2e/` で `npm run typecheck`。書き方の決まりは [テスト計画書](docs/testing.md)「7」 |
| パフォーマンステスト（k6） | リポジトリの一番上で `./performance/run.sh <smoke\|load\|stress\|login\|browser>`。必要なときだけ手元で動かす（CI には入れない）。専用の DB `reizutaimurain_perf` を作って消すので、開発用の DB は変わらない。8080（browser は 5173 も）が空いていること。型の確認は `performance/` で `npm run typecheck`。やり方・基準・結果は [テスト計画書](docs/testing.md)「6」 |

- 開発用サーバーのポートは **画面（Vite）5173・バックエンド（Spring Boot）8080・DB（PostgreSQL）5432・S3 の代わり（RustFS）9000** に固定する。起動・停止はスキル `/dev-up` を使い、別のポートでの起動は `.claude/hooks/guard-ports.sh` が止める
- 開発用サーバーのポートは固定する。使われていても別のポートで起動しない。使っているプロセスを表示してから止め、決まったポートで起動し、止めたものはユーザーに伝える

## プロトタイプ（mock/）

`mock/` は、画面の構成と動きを確かめるための見本。HTML・CSS・JavaScript だけで作り、`mock/index.html` をブラウザで開くだけで動く。

- サーバー・データベース・外部のライブラリは使わない。データは `localStorage`、ログイン状態は `sessionStorage` に保存する
- 画面と動きは [画面設計書](docs/screens.md) と機能定義書（[docs/features/](docs/features.md)）に合わせる。資料と食い違うところを見つけたら、どちらを正とするかをユーザーに確認し、両方をそろえる
- 本番のコード（`frontend/`・`backend/`）から `mock/` のコードを読み込んだり、コピーして使ったりしない。本番は React・Material UI で作り直す
- 利用者が入力した文字は `textContent`（`mock/app.js` の `h()`）で入れ、`innerHTML` は使わない
- 変えたときは、受け入れ基準のうちサーバーなしで確かめられるものを、ブラウザで操作して確かめる

## アーキテクチャ

バックエンド（`backend/src/main/java/com/example/reizutaimurain/`）は Controller → Service → Repository の層に分ける（[API設計書](docs/api.md)「1.2」「1.3」）。

- **DB の読み書きは MyBatis**。`repository/` に Mapper のインターフェース、SQL は `src/main/resources/mapper/*.xml` に書く。値は `#{}` で渡し、`${}` で SQL に埋め込まない。Spring Data JPA・jOOQ は使わない
- **テーブルは Flyway** で作る（`src/main/resources/db/migration/V<番号>__<説明>.sql`）。一度 main に入った SQL ファイルは書き換えず、変更は新しい番号のファイルで足す
- **ログイン**は JWT（Spring Security＋jjwt）。仕組みは [API設計書](docs/api.md)「5. ログインの仕組み」
  - アクセストークン（JWT・5分）とリフレッシュトークン（UUID・30分）を、どちらも **HttpOnly の Cookie** で渡す（`security/AuthCookies`）。画面にトークンを保存させない・`Authorization` ヘッダーは使わない
  - JWT を作る・確かめるのは `security/JwtTokenProvider`。リクエストごとに `security/JwtAuthenticationFilter` が Cookie のアクセストークンを確かめ、ログイン中のユーザーを決める
  - 発行・再発行・ログアウトは `service/TokenService`。リフレッシュトークンは `refresh_tokens` にハッシュで保存し、再発行のたびに作り直す。ログアウトしたアクセストークンは `revoked_access_tokens` に期限まで記録して断る
  - ログイン・登録・再発行・ログアウトの API は `AuthController`。ログイン・登録のときだけ CSRF のトークンを作り直す（Spring Security 標準の作り直しは `SecurityConfig` で止めている。止めないと API を呼ぶたびにトークンが消える）
  - Cookie を使うので CSRF 対策は有効のまま。サーバーに HTTP セッションは作らない（`STATELESS`）
  - 署名の鍵は環境変数 `JWT_SECRET`。未設定なら起動のたびに作る（開発用）
- ログイン中のユーザーは `security/LoginUser`（ユーザーの id だけ）。表示名などは必要なときに DB から読む
- **API 仕様書**は springdoc-openapi が Controller から自動で作る（http://localhost:8080/swagger-ui.html。[API設計書](docs/api.md)「1.6」）。API を足す・変えるときは `@Operation`（「A番号 名前」と説明）と `@ApiResponse`（起きる状態コードと理由）も書く。401・403（CSRF）とエラーの形は `config/OpenApiConfig` がまとめて足す。仕様書のページは開発中だけ出す（`API_DOCS_ENABLED`。`./gradlew bootRun` は `true`、本番は未設定で `404`）
- **エラー**は Service が `InvalidInputException`（400）・`ForbiddenException`（403。他人の投稿など）・`NotFoundException`（404。文言はそのまま画面に出る）を投げ、`controller/ApiExceptionHandler` で `{ "error": …, "fields": {…} }` の形にそろえる。ログインしていない（401）・CSRF（403）は `SecurityConfig` が同じ形で返す
- **画像**は `storage/ImageStorage`（本物は `S3ImageStorage`、AWS SDK）で S3 に保存・削除し、表示用の署名付き URL（1時間）を作る。DB（`post_images`）にはオブジェクトキーだけを持つ。形式はファイルの先頭のバイトで決め（`storage/ImageType`）、5MB 超は 413（`service/UploadedImage`）。`./gradlew bootRun` は RustFS（`compose.yaml`）につなぐ設定を `build.gradle` で渡し、`S3_ENDPOINT` を空にすると AWS の S3 につなぐ。S3 への保存は、トランザクションが取り消されたら消し、投稿の削除・古いアイコンはコミットのあとに消す（`service/ImageCleanup`。投稿の画像とアイコンで共通）。アイコン（A18）は `avatars/{ユーザーID}/{ランダムな文字列}` に保存し、返すときは `avatarUrl` を署名付き URL にする（`ImageStorage.urlOrNull`）。一覧の画像は `IN` でまとめて1回で読む
- **ログ**は1行に1件の JSON（Spring Boot 標準の構造化ログ、logstash 形式）で標準出力に出す（[運用設計書](docs/operations.md)「2. ログの設計」）。API ごとの1行は `logging/RequestLogFilter` が出し、`request_id`・`usr.id` は MDC で同じリクエストのログ全部に付く。ログを足すときは、値を文章に埋め込まず `addKeyValue` で渡す。パスワード・トークン・メールアドレス・本文・検索のキーワードは出さない
- **文字数**は見た目の1文字で数える（`validation/TextLength`、`@GraphemeLength`）。そのため文字数を数える列は `text` にする
- **テスト**は本物の PostgreSQL（Testcontainers）で動かす。API は MockMvc（`controller/Browser` が Cookie と CSRF のトークンを扱う）、Cookie の属性だけは本物のサーバーで確かめる（`CookieAttributesTest`）。画像の保存先は、テストでは S3 につながない `FakeImageStorage`（`TestcontainersConfiguration` で差し替え）。期限切れのアクセストークンは `JwtTokenProvider.createAccessToken(userId, 発行日時)` で作り、リフレッシュトークンの期限切れは DB の `expires_at` を書き換えて再現する
- **テストの進め方**：作ってからまとめてテストを書かず、「失敗するテスト → 実装 → 整理」を小さく繰り返す。ケースの出し方は [テスト計画書](docs/testing.md)
- **層ごとの単体テスト**：機能を足すときは、上の API のテスト（`*ApiTest`）に加えて、変えた層のテストも書く
  - Service（`service/*ServiceTest`）：Repository などを Mockito のモックにし、権限・分岐だけを確かめる。Spring も Docker も使わない
  - Controller（`controller/*ControllerTest`。土台は `ControllerUnitTest`）：`@WebMvcTest` で Service をモックにし、URL・受け取る値・状態コード・JSON を確かめる
  - Mapper（`repository/*MapperTest`。土台は `MapperTest`）：`@MybatisTest` で SQL を使い捨ての PostgreSQL に流す。H2 は使わない（`ON CONFLICT` などの動きが本番と変わるため）。テストごとに取り消されるので、データは残らない

画面（`frontend/src/`）は React・TypeScript・Material UI・React Router で作る（[API設計書](docs/api.md)「1.3」）。

- API は `api/` から呼ぶ。`api/client.ts` の `request()` が、`GET` 以外に CSRF のトークン（Cookie `XSRF-TOKEN` の値）をヘッダー `X-XSRF-TOKEN` で付け、`401` が返ったら再発行（A24）して1回だけ呼び直す。トークンは画面で保存しない
- 画面は `pages/`（S1〜S8）。今あるのは S1 登録・S2 ログイン・S3 タイムライン（`TimelinePage`）・S4 投稿詳細（`PostDetailPage`。コメントも）・S5 プロフィール（`ProfilePage`）・S6 プロフィール編集（`ProfileEditPage`。表示名・自己紹介・アイコン。アイコンは A18 のあとに A17 を送る）・S7 フォロー・フォロワー一覧（`FollowListPage`）・S8 ユーザー検索（`SearchPage`）。ユーザーの1行（S7・S8）は `components/UserRow`。投稿の表示は `components/PostCard`（S4 では `detail`。画像は `components/PostImages` で、押すと拡大）、投稿フォームは `components/PostForm`（画像は4枚まで・プレビュー・1枚ずつ外せる）、編集は `components/EditPostDialog`（開いているあいだだけ描画し、開くたびに今の本文から始める）。削除の確認は `components/ConfirmDialog`（ブラウザ標準の `window.confirm` は使わない）
- いいね（`LikeButton`）とフォロー（`FollowButton`）は、押したらサーバーの返事を待たずに表示を変え、失敗したら戻して「通信に失敗しました」を出す。送っているあいだの次のクリックは無視する
- プロフィールへのリンクは `components/UserLinks`（アイコンと名前）、URL は `paths.ts`
- タイムラインの一覧は自動で入れ替えない（WebSocket は使わない）。新しい投稿は「最新を読み込む」か「新しい投稿があります」を押したときだけ読み直す。60秒ごと（`NEW_POSTS_CHECK_INTERVAL_MS`）に確かめるのは新しい投稿があるかだけ（[F2 機能定義書](docs/features/f2-timeline.md)「4. 決まりごと」）
- 一覧は 20件ずつで、続きは API が返す `nextCursor` を `?cursor=` に付けて読む（バックエンドは `service/Cursor`。投稿は新しい順、コメントは古い順。OFFSET は使わない）。ユーザー検索（A23）だけは並び順が日時ではないので `?page=` の番号で読む（API設計書「A23」）。`%`・`_` は `UserService.escapeLike` でエスケープしてから LIKE に渡す
- 入力のルールは `validation.ts`（サーバーと同じルール。重複はサーバーだけが確かめる）
- テストは Vitest と Testing Library で、`fetch` を偽のサーバーに差し替えて画面の動きを確かめる（`App.test.tsx`）
- 部品ごとの単体テストは、部品と同じ場所の `*.test.tsx` に書く。API を呼ぶ部品は `vi.mock("../api/…")` でモックにし、データは `test/factories.ts`、リンクや画面の移動がある部品は `test/render.tsx` の `renderInRouter` を使う。CSRF・再発行・エラーの扱いは `api/client.test.ts` で確かめる

## Git 運用ルール（厳守）

作業は必ず「Issue → ブランチ → PR → マージ」の順で進める。例外は作らない。

1. **Issue を先に作る**: コードや資料を変える前に `gh issue create` で Issue を登録する（テンプレートは `.github/ISSUE_TEMPLATE/task.md`：背景・やること・完了条件）。既存の Issue があればそれを使う。ラベルは `enhancement`（機能追加）/ `bug`（不具合）/ `documentation`（資料）から選ぶ。
2. **ブランチを切る**: 最新の `main` から `<type>/#<issue番号>-<説明>` の名前で作る。説明は英小文字とハイフン（ケバブケース）で短く。
   - type: `feature`（機能追加）/ `fix`（不具合修正）/ `docs`（資料のみ）/ `refactor`（動作を変えない整理）/ `chore`（設定・依存関係など）
   - 例: `feature/#12-add-login`、`fix/#15-drag-drop-order`、`docs/#20-update-db-design`
   - `#` はシェルでコメント扱いになることがあるので、コマンドではブランチ名を必ず引用符で囲む（例: `git switch -c 'feature/#12-add-login'`）。
   - 1 ブランチ = 1 Issue。関係ない変更を混ぜない。
3. **コミット**: 作業ブランチ上でのみ行う。メッセージは Conventional Commits 形式 `<type>: <説明>` で、type は英語、説明は日本語で変更内容がわかるように書く。
   - type: `feat` / `fix` / `docs` / `refactor` / `chore` / `test` / `style`
   - 例: `feat: ログイン機能を追加`、`fix: ドラッグ後に並び順が崩れる不具合を修正`、`docs: API 仕様書を更新`
4. **PR を作る**: ブランチを push し `gh pr create` で PR を作る（テンプレートは `.github/pull_request_template.md`）。タイトルもコミットと同じ形式にする。本文に `Closes #issue番号` を入れ、マージ時に Issue が自動で閉じるようにする。CI（`backend`・`frontend`・`E2E (pc-chromium)`・`E2E (iphone-webkit)`）はどの PR でも動き、すべて成功しないとマージできない。失敗したら直す。
5. **マージ**: ユーザーの確認を得てから行う。マージ後は作業ブランチを削除する。

`main` への直接 commit / push は禁止。GitHub の Ruleset（`protect-main`）で PR 必須・CI の成功が必須・強制 push 禁止・ブランチ削除禁止にしてあり、Claude Code でも `.claude/hooks/guard-main.sh` が main 上の `git commit` と main への `git push` を止める。

## 規約

- UI の文言は日本語、識別子は英語。
- ユーザー入力は `textContent` などで文字として挿入する（`innerHTML` は固定文字列のみ）。
- 秘密の値（パスワード・API キー・接続先）はコードやコミットに入れず、環境変数で渡す。
- クラウドのものを作る・変える・消す操作は、ユーザーの確認を得てから行う。
- README は機能ができるたびに更新する（最後にまとめない）。
- 品質のレビューの観点と手順は、スキル `/quality-review`（[.claude/skills/quality-review/SKILL.md](.claude/skills/quality-review/SKILL.md)）にまとめてある。資料と実装が食い違ったときにどちらを正とするかの基準もここにある。
- パフォーマンステスト（k6）の動かし方・結果の見方・直す場所は、スキル `/performance-test`（[.claude/skills/performance-test/SKILL.md](.claude/skills/performance-test/SKILL.md)）にまとめてある。まずこれを読み、`performance/` のコードを全部読み直さない。測定はユーザーが頼んだときだけ行い、自動では動かさない。
