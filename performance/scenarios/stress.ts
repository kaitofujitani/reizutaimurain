// ストレス：20 → 50 → 100人と増やし、どこで遅くなるかを見る。約10分。合否は付けない
import type { Options } from "k6/options";
import { TREND_STATS } from "../lib/config.ts";
import { journey, thresholdsByApi } from "../lib/journey.ts";

export const options: Options = {
  stages: [
    { duration: "30s", target: 20 },
    { duration: "2m", target: 20 },
    { duration: "30s", target: 50 },
    { duration: "2m", target: 50 },
    { duration: "30s", target: 100 },
    { duration: "4m", target: 100 },
    { duration: "30s", target: 0 },
  ],
  noCookiesReset: true,
  summaryTrendStats: TREND_STATS,
  // 必ず通る基準。API ごとの行を結果に出すためだけに書く
  thresholds: thresholdsByApi("p(95)>=0", "p(95)>=0"),
};

export default journey;
