# インフラ構成書：reizutaimurain（仮）

| 項目 | 内容 |
|---|---|
| 関連資料 | [要件定義書](requirements.md)（「9. システム構成の概要」）、[技術スタック選定書](tech-stack.md) |
| 更新日 | 2027-01-01 |
| 状態 | 構成は決定（2027-01-01 に、EC2 を使わない形へ変えた）。AWS にはまだ作っていない。大きさなどの細かい設定は、作るときに見直す |

**EC2 は使わない。** サーバー（Spring Boot）は ECS Fargate、画面（React）は S3 + CloudFront、データベースは RDS に置く。

### 構成を変えた理由（2027-01-01）

2026-12-14 には「EC2 1台から画面と API の両方を返す」と決めていた（前の構成は「付録 A」に残す）。次の理由で変えた。

- 講義の課題の構成（ECS Fargate・S3 + CloudFront・RDS・ALB）に合わせて学ぶため
- サーバーの OS の更新や保守がいらなくなる
- 前に S3 + CloudFront を見送った理由は「構成とクッキーの扱いが複雑になる」だった。CloudFront で画面と API を同じドメインにまとめれば、クッキーは今の作りのまま使える（「6. 画面（React）の置き方」）

## 1. 使う AWS のサービス

| サービス | 役割 |
|---|---|
| CloudFront | インターネットからの入口。HTTPS の通信を受け、画面は S3、`/api/*` は ALB に振り分ける |
| S3（画面用） | ビルドした React のファイルを置く |
| S3（画像用） | 投稿画像・アイコン画像の保存 |
| VPC | アプリ専用のネットワーク |
| ALB（Application Load Balancer） | CloudFront から来た API の通信を、動いているコンテナに届ける。コンテナが正常かも確かめる |
| ECS | コンテナの管理役。決めた数のコンテナを動かし、止まったら起動し直す |
| Fargate | コンテナを動かす場所。サーバー（EC2）を自分で用意・管理しなくてよい |
| ECR | Spring Boot の Docker イメージの置き場 |
| RDS for PostgreSQL | データベース |
| Systems Manager（Parameter Store） | 秘密の値の保管 |
| CloudWatch | ログ・メトリクスの確認、アラーム |
| IAM | コンテナに、S3 などを使う権限を与える |

## 2. 構成図

```mermaid
flowchart TB
  U[利用者のブラウザ] -- "HTTPS (443)" --> CF[CloudFront<br>標準のドメイン xxxx.cloudfront.net]

  subgraph AWS[AWS シドニーリージョン ap-southeast-2]
    WEB[(S3<br>画面のファイル<br>公開しない)]
    subgraph VPC[VPC 10.0.0.0/16]
      subgraph PRI_ALB[プライベートサブネット：ALB 2つの AZ]
        ALB[ALB<br>インターネットに公開しない]
      end
      subgraph PUB[パブリックサブネット：アプリ 2つの AZ]
        APP[ECS Fargate<br>Spring Boot のコンテナ]
      end
      subgraph PRI_DB[プライベートサブネット：DB 2つの AZ]
        RDS[(RDS for PostgreSQL)]
      end
      S3EP[VPC エンドポイント<br>S3 用・ゲートウェイ型]
    end
    IMG[(S3<br>画像バケット<br>公開しない)]
    ECR[ECR<br>Docker イメージ]
    SSM[Parameter Store<br>秘密の値]
    CW[CloudWatch<br>ログ・アラーム]
  end

  CF -- "画面（/api/* 以外）" --> WEB
  CF -- "/api/*<br>VPC オリジン・HTTP (80)" --> ALB
  ALB -- "HTTP (8080)" --> APP
  APP -- "PostgreSQL (5432)" --> RDS
  APP -- 画像の保存・削除 --> S3EP --> IMG
  APP -.-> ECR
  APP -.-> SSM
  APP -.-> CW
  U -. "画像の表示（署名付き URL）" .-> IMG
```

### 通信の流れ

1. 利用者のブラウザは、CloudFront に HTTPS でつながる
2. 画面のファイルは、CloudFront が S3 から取り出して返す
3. `/api/*` の通信は、CloudFront が VPC オリジンを通して ALB に送り、ALB が Fargate のコンテナ（Spring Boot）に届ける
4. データは RDS に読み書きする
5. 画像は Spring Boot が S3 に保存する。表示するときは、Spring Boot が期限付きの URL（署名付き URL）を発行し、ブラウザがその URL で S3 から直接画像を読み込む（前の構成と同じ）

### リージョンについて（2026-12-26 追記）

- 構成図は東京リージョン（`ap-northeast-1`）で描いているが、使っている AWS の組織のルール（SCP）で東京が使えなかった。そのため、本物の S3 での確認（画像の投稿・アイコンの変更・削除）は、**シドニー（`ap-southeast-2`）** に作ったバケットで行った。同じ組織で作ったタスク管理アプリも、同じ理由でシドニーにしている
- アプリはリージョンとバケット名を環境変数（`S3_REGION`・`S3_BUCKET`）で受け取り、DB には画像のキーだけを持つ。東京が使えるようになったら、東京にバケットを作り、環境変数を変えるだけで移せる（シドニーに残した画像は自動では移らないので、残すなら `aws s3 sync` でコピーする）
- 本番を公開するときは、EC2・RDS も S3 と同じリージョンに置く

#### シドニーに決めた理由（2026-12-28 追記）

東京に移す方法を調べたうえで、**シドニーのまま進める**と決めた。

- **東京が使えなかった理由**：AWS アカウントは、新しい登録の形（AWS の「new AWS experience」。2026-11-29 に登録）で作った。この形では、登録したときに使えるリージョン（ホームリージョン）が1つ決まり、ほかのリージョンは AWS が管理する組織のルール（SCP）で止められる。登録した当時、選ばれるのはオハイオ・ストックホルム・シドニーだけで、東京は選べなかった（東京が加わったのは 2026-12-23。それより前のアカウントはそのまま）。ホームリージョンはあとから変えられない
- **東京にする方法**：アカウントの「高度な機能（advanced features）」を有効にすると組織の管理者になり、SCP に東京を書き足せば使えるようになる（AWS の説明ページより。実際には試していない）。有効化そのものは無料
- **東京にしなかった理由**：有効化は元に戻せず、月の支出制限（spend limit。今は月 $20 で、超えそうになると AWS が止める）がなくなり、作り直せない。代わりの予算アラート（AWS Budgets）は知らせるだけで止めない。本番では EC2・RDS・ALB・NAT Gateway など、動かしているだけで料金がかかるものを使う予定なので（「8. 費用の目安と注意」）、消し忘れたときに自動で止まる安全装置を残すことを優先した
- **シドニーで困ること**：機能の違いはない（本物の S3 での確認はシドニーで済んでいる）。日本からは画像の読み込みが東京より少し遅い。本当にサービスとして公開する場合は、利用者の情報を海外に置くことの説明が必要になる（学習用なので今は対象外）
- **この資料の読み替え**：構成図・表の `ap-northeast-1`（東京）、AZ の `ap-northeast-1a` / `1c` は、シドニーの `ap-southeast-2` と、その AZ（`ap-southeast-2a` / `2b` など）に読み替える（2027-01-01 追記：今の構成図と表は、はじめからシドニーで書いた。読み替えが要るのは「付録 A」の前の構成だけ）
- **あとで東京に移すとき**：上の「高度な機能」を有効にするか、東京をホームリージョンにした新しいアカウントで作り直す。アプリは環境変数を変えるだけで移せる
- 参考：[AWS Regions for your projects](https://docs.aws.amazon.com/accounts/latest/reference/project-regions.html)、[Activate advanced AWS features](https://docs.aws.amazon.com/accounts/latest/reference/activate-advanced-features.html)、[Managed policies for your organization](https://docs.aws.amazon.com/accounts/latest/reference/scps-and-rcps-for-projects.html)

## 3. ネットワーク

| サブネット | 置くもの | インターネットから |
|---|---|---|
| パブリック（2つの AZ） | Fargate のコンテナ | 入れない（セキュリティグループで ALB からだけにする） |
| プライベート：ALB（2つの AZ） | ALB | 入れない（CloudFront の VPC オリジンからのみ） |
| プライベート：DB（2つの AZ） | RDS | 入れない |

- ALB と RDS は、2つの AZ にサブネットを用意する必要がある（AWS の決まり）
- **NAT Gateway は使わない**。動かしているだけで料金がかかるため。代わりにコンテナをパブリックサブネットに置いてパブリック IP を付け、ECR・Parameter Store・CloudWatch への外向きの通信に使う。外からの通信はセキュリティグループで断る
- コンテナから S3 への通信は、VPC エンドポイント（ゲートウェイ型、無料）を通す
- VPC オリジンを使うには、VPC にインターネットゲートウェイが必要（ALB に外から直接入れるようになるわけではない）

## 4. セキュリティグループ（通してよい通信）

| 名前 | 付ける先 | 受け入れる通信 |
|---|---|---|
| sg-alb | ALB | 80（HTTP）：CloudFront の VPC オリジンからのみ |
| sg-app | Fargate のコンテナ | 8080：sg-alb からのみ |
| sg-db | RDS | 5432：sg-app からのみ |

- ブラウザから AWS の入口（CloudFront）までと、画像の表示は HTTPS にする。CloudFront から ALB、ALB からコンテナまでは、外から入れない AWS の中の通信なので HTTP にする（前の構成の ALB より奥と同じ考え方）

## 5. 主な設定と選んだ理由

| 対象 | 設定 | 理由 |
|---|---|---|
| Fargate | 1台。0.5 vCPU・メモリー 1GB、ARM | 学習用で利用者が少ないため。足りなければ大きくする。ARM のほうが安い |
| Fargate | IAM ロールを2つに分ける。起動用（イメージ・秘密の値の読み取り、ログの書き込み）と、アプリ用（S3 の画像バケットだけの読み書き） | アクセスキーを置かずに済み、アプリに余分な権限を渡さない |
| RDS | シングル AZ。db.t4g.micro、20GB。自動バックアップ 7日 | 費用を抑えるため。止まっても困らない学習用なので、マルチ AZ にはしない |
| RDS | インターネットに公開しない | データベースに外から直接つながれないようにする |
| ALB | ヘルスチェックは Spring Boot の `/actuator/health` | コンテナが動いているかを確かめ、だめなら ECS が入れ替える |
| CloudFront | HTTP で来たら HTTPS へ転送する | 通信を暗号化する（[要件定義書](requirements.md) 5.6） |
| CloudFront | `/api/*` はキャッシュせず、クッキー・ヘッダー・クエリをすべて渡す | ほかの人のデータを返さないようにし、ログインと CSRF 対策を今のまま動かす |
| S3（画面用） | パブリックアクセスをすべてブロックし、CloudFront からだけ読めるようにする（OAC） | 入口を CloudFront だけにする |
| S3（画像用） | パブリックアクセスをすべてブロック。画像は署名付き URL で見せる | 画像の URL を知っているだけの人が、ずっと見られる状態にしない |
| S3（画像用） | オブジェクトキーは `posts/{投稿ID}/{連番}.{拡張子}`、`avatars/{ユーザーID}/{ランダムな文字列}.{拡張子}` | 投稿の削除時にまとめて消しやすくする |
| 秘密の値 | DB のパスワード・JWT の署名の鍵（`JWT_SECRET`）などは Parameter Store（SecureString）に置き、コンテナの起動時に ECS が環境変数として渡す | ソースコードや Git に秘密の値を入れない |
| 費用 | AWS Budgets で月の予算アラートを設定する | 想定外の請求に早く気づく |

## 6. 画面（React）の置き方

ビルドした React のファイルを S3 に置き、CloudFront で配信する。**画面と API は、同じ CloudFront のドメインで返す**（`/api/*` は ALB、それ以外は S3）。

- ブラウザから見ると画面と API が同じドメインなので、CORS（別ドメインからの呼び出しの許可）の設定がいらず、ログインのクッキー（`SameSite=Lax`）もそのまま使える。画面は `/api/…` の形で呼んでいるので、コードも変えなくてよい
- `/posts/1` のような URL を直接開くと、S3 にはそのファイルがない。CloudFront Functions で、画面の URL なら `index.html` を返す。エラーを `index.html` に置き換える設定（カスタムエラーレスポンス）は、API の 403・404 まで書き換えてしまうので使わない

## 7. 今後の拡張

| やりたいこと | すること |
|---|---|
| コンテナを2台以上にする | ECS の台数を増やす。ログインは JWT で、サーバーにログイン状態を持たない。リフレッシュトークンとログアウトしたトークンは RDS に保存している（[API設計書](api.md)「5. ログインの仕組み」）ので、署名の鍵（`JWT_SECRET`）をそろえれば、どのコンテナでも同じように確かめられる |
| データベースを止まりにくくする | RDS をマルチ AZ にする |
| 画像の表示を速くする | 画像も CloudFront から配信する |
| コンテナもプライベートサブネットに置く | NAT Gateway か、ECR・Parameter Store・CloudWatch 用の VPC エンドポイント（インターフェース型）を使う。どちらも時間単位で料金がかかる |

## 8. 費用の目安と注意

シドニーの料金（AWS の公開の料金表。2027-01-01 に確認）。通信量・ログ・S3 の保存量などは含まない。

| 項目 | 1時間 |
|---|---|
| Fargate（ARM、0.5 vCPU・1GB） | 約 $0.024 |
| ALB | 約 $0.025 |
| RDS（db.t4g.micro、20GB） | 約 $0.029 |
| パブリック IP 1つ（コンテナ） | $0.005 |
| **合計** | **約 $0.083（動かし続けると月に約 $60）** |

- **動かし続けると、約10日で月 $20 の支出制限に届く。** 使うときだけ `terraform apply` で作り、終わったら `terraform destroy` で消す
- `destroy` すると RDS のデータも消える。残したいデータがあるときは、先にスナップショットを取る
- 大きさを変えるときは、AWS の料金ページと料金計算ツール（AWS Pricing Calculator）で、作る前に確かめる

## 9. 決まっていないこと

| 項目 | 状況 |
|---|---|
| 独自ドメインを使うか | 使わない（2027-01-01 に決定。[要件定義書](requirements.md)「13.1 決めたこと」Q5）。CloudFront の標準のドメインで HTTPS が使え、証明書（ACM）もドメイン代もいらない |
| 今の AWS アカウントで CloudFront（VPC オリジン）・ECS を使えるか | 未確認。アカウントは組織のルールで使えるものに制限がある（「リージョンについて」）。最初に小さく作って確かめる |

## 10. 環境の作り方

AWS の環境は **Terraform** で作る（[要件定義書](requirements.md)「13.1 決めたこと」Q6）。コードは `infra/` に置き、この資料の構成（ネットワーク・セキュリティグループ・主な設定）をそのまま書く。

- 作る・変える・消す（`terraform apply`・`destroy`）は、ユーザーの確認を得てから行う
- 秘密の値（DB のパスワードなど）は Terraform のコードに書かず、Parameter Store に置く。値は作るときに自動で決め、Terraform の記録（state）にも残さない
- state（何を作ったかの記録）は手元の `infra/terraform.tfstate` に置き、Git には入れない。**なくすと、Terraform で変える・消すことができなくなる**

### 10.1 手順

`infra/` で実行する。Docker Desktop を起動し、`aws login` でログインしておく。

| やること | コマンド |
|---|---|
| 最初の準備 | `terraform init` |
| 作る内容を確かめる（何も作らない） | `terraform plan` |
| 環境を作る。**ここから料金がかかる** | `terraform apply` |
| アプリを載せる・新しい版にする | `bash deploy.sh`（途中で変える内容を確かめて `yes` と入力する） |
| 環境を消す。**DB のデータと画像も消える** | `terraform destroy` |

- 環境を作った直後は、コンテナは動いていない（イメージがまだないため）。`deploy.sh` がイメージを送ってから起動する
- `deploy.sh` は、今のコミットの番号をイメージのタグにする。コミットしていない変更があると止まる
- アプリを載せたあとに `terraform apply` だけを実行すると、コンテナが止まる（`image_tag` が空になるため）。設定を変えたときも `deploy.sh` を使う

### 10.2 ファイルの分け方

| ファイル | 中身 |
|---|---|
| `network.tf`・`security.tf` | ネットワークと、通してよい通信 |
| `cloudfront.tf`・`spa.js` | 入口と、画面の URL で `index.html` を返す処理 |
| `alb.tf`・`ecs.tf`・`iam.tf` | ALB、コンテナ（ECS Fargate・ECR・ログ）、コンテナの権限 |
| `database.tf`・`storage.tf`・`secrets.tf` | RDS、S3、秘密の値 |

## 11. アプリ側で必要な変更

アプリ側の変更は 2027-01-01 に済ませた。環境変数は、Terraform で ECS に渡す。

| 変更 | 理由 | 状態 |
|---|---|---|
| バックエンドの Dockerfile を作る | Fargate はコンテナで動かすため | 済み（`backend/Dockerfile`） |
| Spring Boot Actuator を入れ、`/actuator/health` を出す | ALB のヘルスチェックに使うため | 済み。DB の状態は含めない（DB が止まったときに、コンテナを入れ替え続けないようにするため） |
| HTTPS かどうかを `CloudFront-Forwarded-Proto` で判断する | CloudFront と ALB のあいだは HTTP なので、ALB が付ける `X-Forwarded-Proto` は `http` になる。`http` のままだとクッキーに `Secure` が付かない（[API設計書](api.md)「5.1 トークンの Cookie」） | 済み。本番では環境変数 `FORWARDED_PROTO_HEADER` に `CloudFront-Forwarded-Proto` を渡す |
| `S3_REGION` に `ap-southeast-2` を渡す | 既定の値が東京（`ap-northeast-1`）のため。コードは変えず、環境変数で渡す | Terraform で渡す |

## 付録 A. 前の構成（EC2。2026-12-14〜2026-12-31）

2027-01-01 に今の構成へ変えるまでの設計。比べられるように残す。**今は使わない。**

### A.1 使う AWS のサービス

| サービス | 役割 |
|---|---|
| VPC | アプリ専用のネットワーク。インターネットから入れる場所（パブリック）と入れない場所（プライベート）に分ける |
| ALB（Application Load Balancer） | インターネットからの入口。HTTPS の通信を受け、EC2 に振り分ける |
| EC2 | アプリ（Spring Boot と、ビルドした React の画面）を動かすサーバー |
| RDS for PostgreSQL | データベース |
| S3 | 投稿画像・アイコン画像の保存 |
| ACM（Certificate Manager） | HTTPS 用の証明書（無料） |
| Route 53 | ドメイン名の管理（独自ドメインを使う場合） |
| Systems Manager（Session Manager・Parameter Store） | EC2 へのログイン（SSH を開けずに入る）と、秘密の値の保管 |
| CloudWatch | ログ・メトリクスの確認、アラーム |
| IAM | EC2 に、S3 などを使う権限を与える |

### A.2 構成図

```mermaid
flowchart TB
  U[利用者のブラウザ] -- "HTTPS (443)" --> R53[Route 53<br>ドメイン名]
  R53 --> ALB

  subgraph AWS[AWS 東京リージョン ap-northeast-1]
    subgraph VPC[VPC 10.0.0.0/16]
      subgraph PUB[パブリックサブネット AZ-a / AZ-c]
        ALB[ALB<br>ACM の証明書で HTTPS を受ける]
        NAT[NAT Gateway<br>AZ-a のみ]
      end
      subgraph PRI_APP[プライベートサブネット：アプリ AZ-a / AZ-c]
        EC2[EC2<br>Spring Boot + React の画面]
      end
      subgraph PRI_DB[プライベートサブネット：DB AZ-a / AZ-c]
        RDS[(RDS for PostgreSQL)]
      end
      S3EP[VPC エンドポイント<br>S3 用・ゲートウェイ型]
    end
    S3[(S3<br>画像バケット<br>公開しない)]
    SSM[Systems Manager<br>Parameter Store / Session Manager]
    CW[CloudWatch<br>ログ・アラーム]
  end

  ALB -- "HTTP (8080)" --> EC2
  EC2 -- "PostgreSQL (5432)" --> RDS
  EC2 -- 画像の保存・署名付き URL の発行 --> S3EP --> S3
  EC2 -- 外向きの通信のみ --> NAT
  EC2 -.-> SSM
  EC2 -.-> CW
  U -. "画像の表示（署名付き URL）" .-> S3
```

##### 通信の流れ

1. 利用者のブラウザは、ドメイン名で ALB に HTTPS でつながる
2. ALB が HTTPS を終端し、EC2（Spring Boot）に転送する
3. Spring Boot は、画面（React をビルドしたファイル）と API の両方を返す
4. データは RDS に読み書きする
5. 画像は Spring Boot が S3 に保存する。表示するときは、Spring Boot が期限付きの URL（署名付き URL）を発行し、ブラウザがその URL で S3 から直接画像を読み込む

### A.3 ネットワーク

| サブネット | AZ | 置くもの | インターネットから |
|---|---|---|---|
| パブリック | ap-northeast-1a / 1c | ALB、NAT Gateway | 入れる（ALB の 443 番のみ） |
| プライベート（アプリ） | ap-northeast-1a / 1c | EC2 | 入れない |
| プライベート（DB） | ap-northeast-1a / 1c | RDS | 入れない |

- ALB と RDS は、2つの AZ にサブネットを用意する必要がある（AWS の決まり）。そのため、使うのが片方の AZ だけでも、3種類とも2つずつ作る
- EC2 からインターネットへの外向きの通信（OS の更新など）は NAT Gateway を通す
- EC2 から S3 への通信は、VPC エンドポイント（ゲートウェイ型、無料）を通し、NAT Gateway を通さない

### A.4 セキュリティグループ（通してよい通信）

| 名前 | 付ける先 | 受け入れる通信 |
|---|---|---|
| sg-alb | ALB | 443（HTTPS）：どこからでも。80（HTTP）：どこからでも（443 へ転送するだけ） |
| sg-app | EC2 | 8080：sg-alb からのみ |
| sg-db | RDS | 5432：sg-app からのみ |

- EC2 には SSH（22番）を開けない。保守は Session Manager で入る

### A.5 主な設定と選んだ理由

| 対象 | 設定 | 理由 |
|---|---|---|
| EC2 | 1台。小さいインスタンス（t3.small など） | 学習用で利用者が少ないため。足りなければ大きくする |
| EC2 | IAM ロールで S3 の画像バケットだけを読み書きできるようにする | アクセスキーをサーバーに置かずに済む |
| RDS | シングル AZ。小さいインスタンス（db.t4g.micro など）。自動バックアップ 7日 | 費用を抑えるため。止まっても困らない学習用なので、マルチ AZ にはしない |
| RDS | インターネットに公開しない | データベースに外から直接つながれないようにする |
| ALB | HTTP（80）は HTTPS（443）へ転送する | 通信をすべて暗号化する（[要件定義書](requirements.md) 5.6） |
| ALB | ヘルスチェックは Spring Boot の `/actuator/health` | EC2 のアプリが動いているかを確かめる |
| S3 | パブリックアクセスをすべてブロック。画像は署名付き URL で見せる | 画像の URL を知っているだけの人が、ずっと見られる状態にしない |
| S3 | オブジェクトキーは `posts/{投稿ID}/{連番}.{拡張子}`、`avatars/{ユーザーID}/{ランダムな文字列}.{拡張子}` | 投稿の削除時にまとめて消しやすくする |
| 秘密の値 | DB のパスワード・JWT の署名の鍵（`JWT_SECRET`）などは Parameter Store（SecureString）に置き、EC2 の起動時に環境変数として渡す | ソースコードや Git に秘密の値を入れない |
| 費用 | AWS Budgets で月の予算アラートを設定する | 想定外の請求に早く気づく |

### A.6 画面（React）の置き方

ビルドした React のファイルを Spring Boot に含め、**同じ EC2 から画面と API を返す**。

- 画面と API のドメインが同じになるため、CORS（別ドメインからの呼び出しの許可）の設定がいらず、ログインのクッキーも扱いやすい
- 代わりの案：React を S3 + CloudFront で配信する。表示は速くなるが、構成とクッキーの扱いが複雑になるため、今回は使わない

### A.7 今後の拡張

| やりたいこと | すること |
|---|---|
| EC2 を2台以上にする | Auto Scaling グループにする。ログインは JWT で、サーバーにログイン状態を持たない。リフレッシュトークンとログアウトしたトークンは RDS に保存している（[API設計書](api.md)「5. ログインの仕組み」）ので、署名の鍵（`JWT_SECRET`）をそろえれば、どの EC2 でも同じように確かめられる |
| データベースを止まりにくくする | RDS をマルチ AZ にする |
| 画像の表示を速くする | S3 の前に CloudFront を置く |
| NAT Gateway の費用を減らす | Systems Manager などの VPC エンドポイント（インターフェース型）を使い、NAT Gateway をなくす |

### A.8 費用の目安と注意

- 時間単位で料金がかかる主なもの：EC2、RDS、ALB、NAT Gateway。**使わない期間は EC2・RDS を止める**、または環境ごと消すと費用を抑えられる
- NAT Gateway は動かしているだけで料金がかかり、構成の中で割合が大きくなりやすい
- 料金は AWS の料金ページと料金計算ツール（AWS Pricing Calculator）で、作る前に確かめる

### A.9 決まっていないこと

| 項目 | 状況 |
|---|---|
| 独自ドメインを使うか | 未定（[要件定義書](requirements.md)「13.2 未決事項」Q5）。使わない場合は ALB のドメイン名で使う（その場合は HTTPS 用の証明書を ACM で発行できないため、公開前に決める） |
