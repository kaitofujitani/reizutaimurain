#!/bin/bash
# パフォーマンステスト（k6）を手元で動かす。docs/testing.md「6. パフォーマンステスト」
#   ./performance/run.sh <smoke|load|stress|login|browser> [--keep]
# 専用の DB を作ってデータを入れ → サーバーを起動 → 測定 → 後片付け、までを行う。
# --keep : 遅い SQL を調べられるように、専用の DB を残す（次に動かしたときに作り直す）
# 注意: macOS 標準の bash（3.2）は変数の直後の全角文字を変数名の一部と読むので、${name} のように囲む。
set -euo pipefail

# 消すのはこの名前の DB だけ。開発用の DB（reizutaimurain）には触らない
PERF_DB=reizutaimurain_perf
DB_USER=reizutaimurain

cd "$(dirname "$0")/.."
ROOT=$PWD
REPORTS=$ROOT/performance/reports
TYPE=${1:-}
KEEP=false

case "$TYPE" in
  smoke | load | stress | login | browser) ;;
  *) echo "使い方: ./performance/run.sh <smoke|load|stress|login|browser> [--keep]" >&2; exit 2 ;;
esac
case "${2:-}" in
  "") ;;
  --keep) KEEP=true ;;
  *) echo "知らない引数です: $2" >&2; exit 2 ;;
esac

for tool in k6 docker java curl; do
  command -v "$tool" >/dev/null || { echo "${tool} が見つかりません（k6 は brew install k6 で入ります）" >&2; exit 1; }
done
docker info >/dev/null 2>&1 || { echo "Docker Desktop を起動してください" >&2; exit 1; }

# 動いているサーバーは勝手に止めない。止めるかどうかは使う人が決める
PORTS=8080
[ "$TYPE" = browser ] && PORTS="8080 5173"
for port in $PORTS; do
  if lsof -nP -iTCP:"$port" -sTCP:LISTEN; then
    echo "ポート ${port} が使われています。上のプロセスを止めてから、もう一度実行してください" >&2
    exit 1
  fi
done

compose() { docker compose -f "$ROOT/backend/compose.yaml" "$@"; }
psql_db() { compose exec -T db psql -q -v ON_ERROR_STOP=1 -U "$DB_USER" -d "$1"; }

SERVER_PID=""
WEB_PID=""
DB_STARTED=false
stop() {
  [ -z "$1" ] && return 0
  kill "$1" 2>/dev/null || true
  wait "$1" 2>/dev/null || true
}
cleanup() {
  status=$?
  trap '' INT TERM # 片付けの途中で止めない
  set +e
  echo "--- 後片付け"
  stop "$WEB_PID"
  stop "$SERVER_PID"
  if $KEEP; then
    echo "DB ${PERF_DB} を残しました（次に動かしたときに作り直します）"
  elif echo "DROP DATABASE IF EXISTS ${PERF_DB} WITH (FORCE);" | psql_db postgres; then
    echo "DB ${PERF_DB} を消しました"
  else
    echo "DB ${PERF_DB} を消せませんでした。次に動かしたときに作り直します" >&2
  fi
  # もともと止まっていた DB のコンテナは、止めた状態に戻す
  if $DB_STARTED && ! $KEEP; then compose stop db; fi
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

wait_for() { # $1: URL  $2: 期待する状態コード  $3: PID
  for _ in $(seq 60); do
    kill -0 "$3" 2>/dev/null || break
    [ "$(curl -s -o /dev/null -w '%{http_code}' "$1" || true)" = "$2" ] && return 0
    sleep 1
  done
  echo "${1} が起動しませんでした。${REPORTS} のログを見てください" >&2
  return 1
}

mkdir -p "$REPORTS"

echo "--- ビルド"
# bootRun は起動の速さを優先して Java の最適化を抑えるので、本番と同じく jar で動かす
(cd backend && ./gradlew -q bootJar)
if [ "$TYPE" = browser ]; then
  # 開発用（npm run dev）の画面は本番より遅いので、ビルドした画面で測る
  (cd frontend && npm run build >"$REPORTS/web-build.log")
fi

echo "--- 専用の DB（${PERF_DB}）を作る"
if [ -z "$(compose ps -q --status running db)" ]; then
  DB_STARTED=true
fi
compose up -d --wait db
echo "DROP DATABASE IF EXISTS ${PERF_DB} WITH (FORCE);" | psql_db postgres
echo "CREATE DATABASE ${PERF_DB};" | psql_db postgres

echo "--- サーバーを起動（8080）"
# 画像は使わないので RustFS は起動しない。万一のときも AWS につながらないように、接続先は手元にする
DB_URL="jdbc:postgresql://localhost:5432/${PERF_DB}" DB_USERNAME=$DB_USER DB_PASSWORD=reizutaimurain \
  S3_ENDPOINT=http://localhost:9000 S3_BUCKET=performance-test \
  java -jar backend/build/libs/reizutaimurain-0.0.1-SNAPSHOT.jar >"$REPORTS/server.log" 2>&1 &
SERVER_PID=$!
wait_for http://localhost:8080/api/me 401 "$SERVER_PID"

echo "--- データを入れる"
psql_db "$PERF_DB" <performance/seed/seed.sql

if [ "$TYPE" = browser ]; then
  echo "--- 画面を起動（5173）"
  (cd frontend && exec node_modules/.bin/vite preview --port 5173 --strictPort) >"$REPORTS/web.log" 2>&1 &
  WEB_PID=$!
  wait_for http://localhost:5173/ 200 "$WEB_PID"
fi

NAME=$TYPE-$(date +%Y%m%d-%H%M%S)
echo "--- 測定（${TYPE}）"
# tee -i : Ctrl+C のときも、k6 が最後に出す結果まで保存する
result=0
K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_EXPORT="$REPORTS/$NAME.html" \
  k6 run --summary-mode=full "performance/scenarios/$TYPE.ts" 2>&1 | tee -i "$REPORTS/$NAME.txt" || result=$?

echo "レポート: performance/reports/${NAME}.html（文字の結果は .txt）"
[ "$result" = 99 ] && echo "合格基準を満たさなかった項目があります" >&2
exit "$result"
