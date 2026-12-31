#!/bin/bash
# E2E テスト（Playwright）を手元で動かす。docs/testing.md「7. E2E テスト」
#   ./e2e/run.sh                      全部
#   ./e2e/run.sh --project=pc-chromium tests/auth.spec.ts   一部だけ（引数はそのまま playwright test に渡す）
# 使い捨ての DB と画像の保存先を作り → サーバーと画面を起動 → テスト → すべて消す、までを行う。
# 注意: macOS 標準の bash（3.2）は変数の直後の全角文字を変数名の一部と読むので、${name} のように囲む。
set -euo pipefail

# Docker のプロジェクト名。開発用（reizutaimurain）と分けると、ボリューム（データ）も別になる。
# 後片付けはこの名前のボリュームごと消すので、開発用の名前に変えないこと
E2E_PROJECT=reizutaimurain-e2e

cd "$(dirname "$0")/.."
ROOT=$PWD
LOGS=$ROOT/e2e/logs

for tool in docker java npm curl; do
  command -v "$tool" >/dev/null || { echo "${tool} が見つかりません" >&2; exit 1; }
done
docker info >/dev/null 2>&1 || { echo "Docker Desktop を起動してください" >&2; exit 1; }

compose() { docker compose -p "$E2E_PROJECT" -f "$ROOT/backend/compose.yaml" "$@"; }

# 動いているサーバーは勝手に止めない。止めるかどうかは使う人が決める
require_free() {
  for port in "$@"; do
    if lsof -nP -iTCP:"$port" -sTCP:LISTEN; then
      echo "ポート ${port} が使われています。開発用のサーバーを止めてから、もう一度実行してください" >&2
      exit 1
    fi
  done
}
require_free 8080 5173
compose down -v --remove-orphans 2>/dev/null # 前回の強制終了などで残ったものを消す
require_free 5432 9000

SERVER_PID=""
WEB_PID=""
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
  if compose down -v 2>/dev/null; then
    echo "テストのデータ（DB・画像）を消しました"
  else
    echo "テストのデータを消せませんでした。次に動かしたときに消します" >&2
  fi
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
  echo "${1} が起動しませんでした。${LOGS} のログを見てください" >&2
  return 1
}

mkdir -p "$LOGS"

echo "--- ビルドと、使い捨ての DB・画像の保存先の用意"
[ -d e2e/node_modules ] || (cd e2e && npm ci)
(cd e2e && npx playwright install chromium webkit) # 入っていれば何もしない
compose up -d --wait 2>"$LOGS/compose.log" || { cat "$LOGS/compose.log" >&2; exit 1; }
(cd backend && ./gradlew -q bootJar)
(cd frontend && npm run build >"$LOGS/web-build.log")

echo "--- サーバー（8080）と画面（5173）を起動"
# 鍵は compose.yaml の、手元だけで使う値。接続先を手元に固定し、AWS や開発用のデータにつながらないようにする
DB_URL=jdbc:postgresql://localhost:5432/reizutaimurain DB_USERNAME=reizutaimurain DB_PASSWORD=reizutaimurain \
  java -jar backend/build/libs/reizutaimurain-0.0.1-SNAPSHOT.jar \
  --app.s3.endpoint=http://localhost:9000 --app.s3.bucket=e2e-images --app.s3.create-bucket=true \
  --app.s3.access-key=reizutaimurain --app.s3.secret-key=reizutaimurain >"$LOGS/server.log" 2>&1 &
SERVER_PID=$!
(cd frontend && exec node_modules/.bin/vite preview --port 5173 --strictPort) >"$LOGS/web.log" 2>&1 &
WEB_PID=$!
wait_for http://localhost:8080/api/me 401 "$SERVER_PID"
wait_for http://localhost:5173/ 200 "$WEB_PID"

echo "--- テスト"
result=0
(cd e2e && npx playwright test "$@") || result=$?
echo "レポート: e2e/playwright-report/index.html（cd e2e && npm run report で開く）"
exit "$result"
