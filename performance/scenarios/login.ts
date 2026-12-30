// ログイン：10人が1〜3秒おきにログインし続ける。1分30秒。
// BCrypt はわざと重い処理で、混ぜるとほかの API の遅さが見えにくくなるので分けて測る
import { sleep } from "k6";
import exec from "k6/execution";
import type { Options } from "k6/options";
import { login } from "../lib/client.ts";
import { FAILED_RATE, LOGIN_P95, TREND_STATS, USER_COUNT } from "../lib/config.ts";

export const options: Options = {
  stages: [
    { duration: "15s", target: 10 },
    { duration: "1m", target: 10 },
    { duration: "15s", target: 0 },
  ],
  summaryTrendStats: TREND_STATS,
  thresholds: {
    "http_req_duration{kind:login}": [LOGIN_P95],
    http_req_failed: [FAILED_RATE],
  },
};

export default function () {
  // 繰り返すたびに Cookie が空になり、別のユーザーとしてログインする
  login((exec.scenario.iterationInTest % USER_COUNT) + 1, "login");
  sleep(1 + Math.random() * 2);
}
