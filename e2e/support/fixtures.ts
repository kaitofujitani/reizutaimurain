// テストで共通に使うもの。ユーザーは画面から登録し、テストごとに新しく作る
import { randomUUID } from "node:crypto";
import { test as base, expect, type BrowserContext, type Locator, type Page } from "@playwright/test";

export const PASSWORD = "password123";

export interface User {
  page: Page;
  username: string;
  displayName: string;
  email: string;
}

export function newAccount(displayName: string): Omit<User, "page"> {
  const username = `e2e_${randomUUID().slice(0, 8)}`;
  return { username, displayName, email: `${username}@example.com` };
}

export async function fillSignup(page: Page, account: Omit<User, "page">) {
  await page.getByLabel("ユーザー名").fill(account.username);
  await page.getByLabel("表示名").fill(account.displayName);
  await page.getByLabel("メールアドレス").fill(account.email);
  await page.getByLabel("パスワード").fill(PASSWORD);
  await page.getByRole("button", { name: "登録する" }).click();
}

export async function login(page: Page, email: string, password: string) {
  await page.getByLabel("メールアドレス").fill(email);
  await page.getByLabel("パスワード").fill(password);
  await page.getByRole("button", { name: "ログイン" }).click();
}

export async function expectTimeline(page: Page) {
  await expect(page.getByRole("tab", { name: "すべて" })).toBeVisible();
  await expect(page).toHaveURL("/");
}

export async function expectLogin(page: Page) {
  await expect(page).toHaveURL("/login");
  await expect(page.getByRole("button", { name: "ログイン" })).toBeVisible();
}

/** 本文でタイムライン・プロフィールの投稿を探す */
export function postCard(page: Page, body: string): Locator {
  return page.getByRole("article").filter({ hasText: body });
}

/** タイムラインで投稿し、一番上に出るのを待つ */
export async function createPost(page: Page, body: string) {
  await page.getByLabel("投稿の本文").fill(body);
  await page.getByRole("button", { name: "投稿", exact: true }).click();
  await expect(page.getByRole("article").first()).toContainText(body);
}

/** 操作して、サーバーへの保存が終わるまで待つ。いいね・フォローは返事を待たずに表示が変わるので、表示だけでは保存されたか分からない */
export async function waitForSave(page: Page, path: string, action: () => Promise<void>) {
  const response = page.waitForResponse((r) => r.request().method() !== "GET" && r.url().endsWith(path));
  await action();
  expect((await response).ok()).toBe(true);
}

/** 投稿詳細を開き、その URL のパス（/posts/123）を返す */
export async function openPost(page: Page, body: string): Promise<string> {
  await postCard(page, body).getByRole("link", { name: body }).click();
  await expect(page).toHaveURL(/\/posts\/\d+$/);
  return new URL(page.url()).pathname;
}

/** 画面にボタンがない操作を、ログイン中のブラウザの中から API に直接送る。状態コードを返す */
export function callApi(page: Page, method: string, path: string, body?: unknown): Promise<number> {
  return page.evaluate(
    async ({ method, path, body }) => {
      const token = document.cookie.match(/XSRF-TOKEN=([^;]+)/)?.[1] ?? "";
      const res = await fetch(path, {
        method,
        headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": decodeURIComponent(token) },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      return res.status;
    },
    { method, path, body },
  );
}

/** 投稿の件数をそろえる準備用に、ログイン中のブラウザの中から API で順に投稿する（投稿の操作そのものは createPost で確かめる） */
export async function createPostsByApi(page: Page, bodies: string[]) {
  const statuses = await page.evaluate(async (bodies) => {
    const token = document.cookie.match(/XSRF-TOKEN=([^;]+)/)?.[1] ?? "";
    const result: number[] = [];
    for (const body of bodies) {
      const form = new FormData();
      form.append("body", body);
      const headers = { "X-XSRF-TOKEN": decodeURIComponent(token) };
      result.push((await fetch("/api/posts", { method: "POST", headers, body: form })).status);
    }
    return result;
  }, bodies);
  expect(statuses).toEqual(bodies.map(() => 201));
}

/** newUser：別々のブラウザ（Cookie を共有しない）で、登録してログインした状態のユーザーを作る */
export const test = base.extend<{ newUser: (displayName: string) => Promise<User> }>({
  newUser: async ({ browser }, use) => {
    const contexts: BrowserContext[] = [];
    await use(async (displayName) => {
      const context = await browser.newContext();
      contexts.push(context);
      const page = await context.newPage();
      const account = newAccount(displayName);
      await page.goto("/signup");
      await fillSignup(page, account);
      await expectTimeline(page);
      return { page, ...account };
    });
    for (const context of contexts) await context.close();
  },
});

export { expect };
