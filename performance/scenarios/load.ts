// ロード：20人まで増やして維持する。約8分。
// アクセストークンの期限（5分）より長くして、再発行も通す
import type { Options } from "k6/options";
import { FAILED_RATE, READ_P95, TREND_STATS, WRITE_P95 } from "../lib/config.ts";
import { journey, thresholdsByApi } from "../lib/journey.ts";

export const options: Options = {
  stages: [
    { duration: "1m", target: 20 },
    { duration: "6m", target: 20 },
    { duration: "1m", target: 0 },
  ],
  noCookiesReset: true,
  summaryTrendStats: TREND_STATS,
  thresholds: {
    "http_req_duration{kind:read}": [READ_P95],
    "http_req_duration{kind:write}": [WRITE_P95],
    http_req_failed: [FAILED_RATE],
    ...thresholdsByApi(READ_P95, WRITE_P95),
  },
};

export default journey;
