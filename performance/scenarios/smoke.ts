// スモーク：1人で1分。スクリプトと環境が正しく動くかを確かめる（速さは判定しない）
import type { Options } from "k6/options";
import { TREND_STATS } from "../lib/config.ts";
import { journey } from "../lib/journey.ts";

export const options: Options = {
  vus: 1,
  duration: "1m",
  noCookiesReset: true,
  summaryTrendStats: TREND_STATS,
  thresholds: { checks: ["rate==1"], http_req_failed: ["rate==0"] },
};

export default journey;
