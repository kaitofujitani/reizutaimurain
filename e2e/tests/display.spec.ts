// すべての画面の表示：横のはみ出し（要件定義書 5.2）とアクセシビリティ（5.5）。docs/testing.md「7.3」の D1・D2
import AxeBuilder from "@axe-core/playwright";
import type { Page } from "@playwright/test";
import { createPost, expect, openPost, test, type User } from "../support/fixtures.ts";

/** はみ出しやすいように、切れ目のない長い文字を入れたユーザーと投稿を作り、S3〜S8 の URL を返す */
async function prepareScreens({ page, username }: User): Promise<string[]> {
  await page.goto("/settings/profile");
  await page.getByLabel("自己紹介").fill("W".repeat(160));
  await page.getByRole("button", { name: "保存" }).click();
  await expect(page).toHaveURL(`/users/${username}`);

  await page.goto("/");
  const body = `${username}${"W".repeat(200)}`;
  await createPost(page, body);
  const post = await openPost(page, body);
  await page.getByLabel("コメントの本文").fill("W".repeat(280));
  await page.getByRole("button", { name: "送信" }).click();
  await expect(page.getByRole("list", { name: "コメント" }).getByRole("listitem")).toHaveCount(1);

  const profile = `/users/${username}`;
  return ["/", post, profile, "/settings/profile", `${profile}/following`, `${profile}/followers`, `/search?q=${username}`];
}

async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.getByRole("link", { name: "自分のプロフィール" })).toBeVisible();
  await expect(page.getByLabel("読み込み中")).toHaveCount(0);
}

async function expectNoOverflow(page: Page, path: string) {
  for (const width of [360, 768, 1920]) {
    await page.setViewportSize({ width, height: 800 });
    const over = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    await expect.poll(over, { message: `${path} が幅 ${width}px で横にはみ出している` }).toBeLessThanOrEqual(0);
  }
}

/** WCAG 2.1 の A・AA のうち、自動で確かめられるもの（色の差、名前のないボタンなど） */
async function expectAccessible(page: Page, screen: string) {
  const { violations } = await new AxeBuilder({ page }).withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"]).analyze();
  const found = violations.map((v) => `${v.id}: ${v.help} → ${v.nodes.map((n) => n.target.join(" ")).join(", ")}`);
  expect.soft(found, `${screen} のアクセシビリティ`).toEqual([]);
}

test("D1 幅 360px〜1920px で、どの画面も横にスクロールしない", async ({ page, newUser }) => {
  for (const path of ["/signup", "/login"]) {
    await page.goto(path);
    await expect(page.getByLabel("パスワード")).toBeVisible();
    await expectNoOverflow(page, path);
  }
  const user = await newUser("W".repeat(50));
  for (const path of await prepareScreens(user)) {
    await open(user.page, path);
    await expectNoOverflow(user.page, path);
  }
});

test("D2 どの画面にも、アクセシビリティの違反がない", async ({ page, newUser }) => {
  for (const path of ["/signup", "/login"]) {
    await page.goto(path);
    await expect(page.getByLabel("パスワード")).toBeVisible();
    await expectAccessible(page, path);
  }
  const user = await newUser("見やすさの人");
  const paths = await prepareScreens(user);
  for (const path of paths) {
    await open(user.page, path);
    await expectAccessible(user.page, path);
  }

  await open(user.page, paths[1]);
  await user.page.getByRole("button", { name: "編集" }).click();
  const dialog = user.page.getByRole("dialog", { name: "投稿を編集" });
  await expect(dialog).toBeVisible();
  // 開くときの動きの途中だと、薄い色で判定されてしまう
  await expect.poll(() => user.page.evaluate(() => document.getAnimations().length)).toBe(0);
  await expectAccessible(user.page, "投稿の編集");
});
