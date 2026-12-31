---
name: performance-test
description: このリポジトリのパフォーマンステスト（負荷試験・k6）を動かす、前回の結果を読んで説明する、シナリオや基準を変える。「パフォーマンステストして」「負荷試験して」「k6 を動かして」「速さを測って」「何人まで耐えられるか」「前より遅くなっていないか比べて」「レポートを説明して」と言われたときに使う。時間がかかり PC に負荷もかけるので、測定はユーザーが頼んだときだけ行い、実装や品質チェックのついでに自動で動かさない。
---

# パフォーマンステスト（/performance-test）

**コードを全部読み直さなくてよいように、必要なことをここにまとめてある。** 目的・基準・前回の結果は [テスト計画書](../../../docs/testing.md)「6. パフォーマンステスト」にある。

## 動かすときのルール

- **測定は、ユーザーが頼んだときだけ行う**。CI・フック・品質チェックから自動で動かさない
- SQL・索引・一覧の API を変えたときは、「測りますか？」と提案するだけにする
- 結果の説明を頼まれただけなら測り直さず、`performance/reports/` の新しい `.txt` か、テスト計画書「6.7」を読む

## 動かし方

リポジトリの一番上で実行する。DB の用意から後片付けまで `run.sh` が行う。

| 知りたいこと | コマンド | 測定の時間 |
|---|---|---|
| スクリプトが動くか（変えたあと） | `./performance/run.sh smoke` | 1分 |
| API の速さ・変更の前後の比較（迷ったらこれ） | `./performance/run.sh load` | 8分 |
| 何人まで耐えるか | `./performance/run.sh stress` | 10分 |
| ログインの速さ | `./performance/run.sh login` | 1分30秒 |
| 主な画面と操作の結果が、画面に出るまでの時間 | `./performance/run.sh browser` | 3分 |

1. Docker Desktop を起動する。8080（`browser` は 5173 も）が使われていると止まるので、使っているものをユーザーに伝えてから止める
2. **バックグラウンドで**実行し、終わるのを待つ。同時に2つ動かさない（ポートが重なり、数字も正しくなくなる）
   - Mac がスリープすると結果が正しくなくなるので、`caffeinate -is ./performance/run.sh <種類>` で動かす
3. 終了コードを見る：`0` 合格、`99` 基準を外れた項目がある、ほかは失敗（`performance/reports/server.log` を見る）
4. 比べるときは、同じ PC で、変更の前と後に同じ種類を動かす

## 結果の伝え方

- `.txt` の `✓`・`✗` と、API ごとの **p95** を見る。平均だけで判断しない
- 合否 → 一番遅い API → 原因 → 次にすること、の順で、専門用語には説明を添えて伝える
- 手元の数字は本番の速さを保証しないことを添える
- `browser` の `browser_http_req_failed` は 0 にならない。ログイン画面が最初に呼ぶ A4 の `401` で、正常な動き
- 原因は推測で決めない。`--keep` で DB を残し、`docker compose -f backend/compose.yaml exec -T db psql -U reizutaimurain -d reizutaimurain_perf` で SQL を `EXPLAIN ANALYZE` する。残した DB は、次に動かすと作り直し、終わると消える
- 結果を残すときは、テスト計画書「6.7」を更新する。遅い API を直すのは別の Issue にする

## 変えるときに直す場所

| 変えたいもの | 場所 |
|---|---|
| 人数・時間 | `performance/scenarios/<種類>.ts` の `options` |
| 合格基準 | `performance/lib/config.ts` |
| 操作の種類・割合、測る API | `performance/lib/journey.ts`。API を足したら `READ_NAMES`・`WRITE_NAMES` にも足す（足さないと結果に出ない） |
| ブラウザで測る画面・操作 | `performance/scenarios/browser.ts` の `SCREENS`・`ACTIONS` |
| ログイン・CSRF・再発行 | `performance/lib/client.ts` |
| データの件数 | `performance/seed/seed.sql` と `lib/config.ts`（両方を同じ値に） |
| 起動・後片付け | `performance/run.sh` |

変えたら `cd performance && npm install && npm run typecheck` と `smoke` で確かめ、テスト計画書「6」も直す。

## 守ること

- 接続先を localhost 以外に変えない（AWS に負荷をかけると、費用や停止につながる）
- `run.sh` が消す DB は `reizutaimurain_perf` だけ。開発用の DB（`reizutaimurain`）やボリュームを消す処理を足さない
