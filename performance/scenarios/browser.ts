// ブラウザ：20人分の負荷を API にかけながら、ブラウザ1つでタイムラインを開き、利用者が見るまでの時間を測る。約3分。
// 要件定義書「5.3 速さ」の「2秒以内にタイムラインを表示する」を確かめる
import { check, sleep } from "k6";
import { browser } from "k6/browser";
import { Trend } from "k6/metrics";
import type { Options } from "k6/options";
import { FAILED_RATE, PASSWORD, TREND_STATS, USER_COUNT, WEB_URL, email } from "../lib/config.ts";
import { journey } from "../lib/journey.ts";

const timelineVisible = new Trend("timeline_visible", true);

export const options: Options = {
  scenarios: {
    api: {
      executor: "ramping-vus",
      exec: "api",
      stages: [
        { duration: "30s", target: 20 },
        { duration: "2m30s", target: 20 },
      ],
    },
    browser: {
      executor: "constant-vus",
      exec: "openTimeline",
      vus: 1,
      startTime: "30s",
      duration: "2m30s",
      options: { browser: { type: "chromium" } },
    },
  },
  noCookiesReset: true,
  summaryTrendStats: TREND_STATS,
  thresholds: {
    timeline_visible: ["p(95)<2000"],
    [`browser_web_vital_lcp{url:${WEB_URL}/}`]: ["p(95)<2000"],
    http_req_failed: [FAILED_RATE],
    checks: ["rate>0.99"],
  },
};

export const api = journey;

export async function openTimeline() {
  const context = await browser.newContext();
  const page = await context.newPage();
  try {
    await page.goto(`${WEB_URL}/login`);
    // 負荷をかけるほうのユーザー（1番から）と重ならないように、最後のユーザーを使う
    await page.locator("#email").fill(email(USER_COUNT));
    await page.locator("#password").fill(PASSWORD);
    await page.locator('button[type="submit"]').click();
    await page.locator("article").first().waitFor();

    // ここから測る：タイムラインの URL を開き直し、最初の投稿が見えるまで
    const start = Date.now();
    await page.goto(`${WEB_URL}/`, { waitUntil: "domcontentloaded" });
    await page.locator("article").first().waitFor();
    timelineVisible.add(Date.now() - start);

    const count = await page.locator("article").count();
    check(count, { "投稿が20件表示される": (n) => n === 20 });
  } finally {
    await page.close();
    await context.close();
  }
  sleep(1);
}
