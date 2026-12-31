// 接続先とテストデータの決まり。
// ほかのサーバー（AWS など）に負荷をかけないよう、接続先は手元に固定し、環境変数では変えられないようにしている

export const API_URL = "http://localhost:8080";
export const WEB_URL = "http://localhost:5173";

// seed/seed.sql と同じ値にする
export const USER_COUNT = 1000;
export const POST_COUNT = 50000;
export const PASSWORD = "password123";

export function username(n: number): string {
  return `perfuser${String(n).padStart(4, "0")}`;
}

export function email(n: number): string {
  return `${username(n)}@example.com`;
}

/** 1 以上 max 以下の整数 */
export function randomInt(max: number): number {
  return Math.floor(Math.random() * max) + 1;
}

/** 表示する統計。合否は p95 で決め、p99 は記録だけにする */
export const TREND_STATS = ["avg", "med", "p(95)", "p(99)", "max", "count"];

/** 合格基準（docs/testing.md「6.4 合格基準」） */
export const READ_P95 = "p(95)<500";
export const WRITE_P95 = "p(95)<1000";
export const LOGIN_P95 = "p(95)<800";
/** ブラウザで画面を開いてから見えるまで（要件定義書 5.3 の2秒）と、画面の中の操作の結果が出るまで */
export const SCREEN_P95 = "p(95)<2000";
export const ACTION_P95 = "p(95)<1000";
/** 表示中に画面の中身がずれた大きさ（CLS）。時間ではなく点数で、0 ならずれていない */
export const CLS_P95 = "p(95)<0.1";
export const FAILED_RATE = "rate<0.01";
