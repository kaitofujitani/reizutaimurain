// ブラウザ：20人分の負荷を API にかけながら、ブラウザ1つで主な画面と操作を順に行い、利用者が見るまでの時間を測る。約3分。
// 要件定義書「5.3 速さ」の「2秒以内にタイムラインを表示する」を確かめる。ほかの画面も同じ2秒を目安にする
import { check, sleep } from "k6";
import { browser, type Page } from "k6/browser";
import exec from "k6/execution";
import { Trend } from "k6/metrics";
import type { Options } from "k6/options";
import { ACTION_P95, CLS_P95, FAILED_RATE, PASSWORD, POST_COUNT, SCREEN_P95, TREND_STATS, USER_COUNT, WEB_URL, email, username } from "../lib/config.ts";
import { journey } from "../lib/journey.ts";

/** 操作を始めてから、見たいものが画面に出るまでの時間。画面・操作の名前は step のタグで分ける */
const visible = new Trend("visible", true);

// FCP・LCP・CLS は URL ごとに集計されるので、開く投稿・ユーザー・検索のキーワードは毎回同じにする
const SCREENS = [
  { step: "S3 タイムライン", url: `${WEB_URL}/`, selector: "article" },
  { step: "S4 投稿詳細", url: `${WEB_URL}/posts/${POST_COUNT}`, selector: "article" },
  { step: "S5 プロフィール", url: `${WEB_URL}/users/${username(500)}`, selector: "article" },
  { step: "S8 ユーザー検索", url: `${WEB_URL}/search?q=user`, selector: 'ul[aria-label="検索結果"] li' },
];
const LOGIN_SCREEN = "S2 ログイン（初めて開く）";
const ACTIONS = { login: "ログイン → タイムライン", more: "もっと見る → 続き", post: "投稿 → 一覧に出る" };

const thresholds: Record<string, string[]> = {
  http_req_failed: [FAILED_RATE],
  checks: ["rate>0.99"],
  [`visible{step:${LOGIN_SCREEN}}`]: [SCREEN_P95],
  [`visible{step:${ACTIONS.login}}`]: [SCREEN_P95],
  [`visible{step:${ACTIONS.more}}`]: [ACTION_P95],
  [`visible{step:${ACTIONS.post}}`]: [ACTION_P95],
};
for (const { step, url } of SCREENS) {
  thresholds[`visible{step:${step}}`] = [SCREEN_P95];
  thresholds[`browser_web_vital_fcp{url:${url}}`] = [SCREEN_P95];
  thresholds[`browser_web_vital_lcp{url:${url}}`] = [SCREEN_P95];
  thresholds[`browser_web_vital_cls{url:${url}}`] = [CLS_P95];
}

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
      exec: "openScreens",
      vus: 1,
      startTime: "30s",
      duration: "2m30s",
      options: { browser: { type: "chromium" } },
    },
  },
  noCookiesReset: true,
  summaryTrendStats: TREND_STATS,
  thresholds,
};

export const api = journey;

/** action を始めてから、selector の nth 番目（0から）が見えるまでを測る */
async function measure(page: Page, step: string, selector: string, action: () => Promise<unknown>, nth = 0) {
  const start = Date.now();
  await action();
  await page.locator(selector).nth(nth).waitFor();
  visible.add(Date.now() - start, { step });
}

export async function openScreens() {
  // 毎回新しいブラウザの状態で始めるので、最初の画面は JavaScript のダウンロードも含む（2画面目からはキャッシュが効く）
  const context = await browser.newContext();
  const page = await context.newPage();
  try {
    await measure(page, LOGIN_SCREEN, "#email", () => page.goto(`${WEB_URL}/login`, { waitUntil: "domcontentloaded" }));

    // 負荷をかけるほうのユーザー（1番から）と重ならないように、最後のユーザーを使う
    await page.locator("#email").fill(email(USER_COUNT));
    await page.locator("#password").fill(PASSWORD);
    await measure(page, ACTIONS.login, "article", () => page.locator('button[type="submit"]').click());

    for (const { step, url, selector } of SCREENS) {
      await measure(page, step, selector, () => page.goto(url, { waitUntil: "domcontentloaded" }));
    }

    await page.goto(`${WEB_URL}/`, { waitUntil: "domcontentloaded" });
    await page.locator("article").first().waitFor();
    const count = await page.locator("article").count();
    check(count, { "投稿が20件表示される": (n) => n === 20 });

    // 21件目が見えたら、続きが出ている
    await measure(page, ACTIONS.more, "article", () => page.getByRole("button", { name: "もっと見る" }).click(), 20);

    const body = `ブラウザの計測 ${exec.scenario.iterationInTest}-${Date.now()}`;
    await page.getByLabel("投稿の本文").fill(body);
    const start = Date.now();
    await page.locator('form button[type="submit"]').click();
    await page.locator("article").filter({ hasText: body }).waitFor();
    visible.add(Date.now() - start, { step: ACTIONS.post });
  } finally {
    await page.close();
    await context.close();
  }
  sleep(1);
}
