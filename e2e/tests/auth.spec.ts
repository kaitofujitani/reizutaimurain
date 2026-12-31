// F1 ユーザー登録・ログイン（受け入れ基準 T1〜T5・T21・T25）
import { PASSWORD, createPost, expect, expectLogin, expectTimeline, fillSignup, login, newAccount, test } from "../support/fixtures.ts";

test("T1・T3・T21 登録 → ログアウト → ログイン → ログアウト", async ({ page }) => {
  const account = newAccount("登録する人");
  await page.goto("/login");
  await page.getByRole("link", { name: "新規登録はこちら" }).click();
  await fillSignup(page, account);
  await expectTimeline(page);

  await page.getByRole("button", { name: "ログアウト" }).click();
  await expectLogin(page);

  await login(page, account.email, PASSWORD);
  await expectTimeline(page);
  await createPost(page, `ログインして投稿 ${account.username}`);

  await page.getByRole("button", { name: "ログアウト" }).click();
  await expectLogin(page);
  // ログアウトしたら、URL を直接開いてもタイムラインは出ない
  await page.goto("/");
  await expectLogin(page);
});

test("T2 使われているユーザー名・メールアドレスでは登録できない", async ({ page, newUser }) => {
  const used = await newUser("先に登録した人");
  const other = newAccount("あとの人");

  await page.goto("/signup");
  await fillSignup(page, { ...other, username: used.username });
  await expect(page.getByText("すでに使われています")).toBeVisible();
  await expect(page.getByLabel("ユーザー名")).toHaveAttribute("aria-invalid", "true");

  await page.reload();
  await fillSignup(page, { ...other, email: used.email });
  await expect(page.getByText("すでに使われています")).toBeVisible();
  await expect(page.getByLabel("メールアドレス")).toHaveAttribute("aria-invalid", "true");
  await expect(page).toHaveURL("/signup");
});

test("T4 間違ったパスワードではログインできない", async ({ page, newUser }) => {
  const user = await newUser("ログインする人");
  await page.goto("/login");
  await login(page, user.email, "wrong-password");
  await expect(page.getByRole("alert")).toHaveText("メールアドレスまたはパスワードが違います");
  await expectLogin(page);
});

test("T5 ログインせずに開くと、ログイン画面になる", async ({ page }) => {
  for (const path of ["/", "/posts/1", "/users/someone", "/settings/profile", "/search?q=abc"]) {
    await page.goto(path);
    await expectLogin(page);
  }
});

test("ログインせずに検索画面（キーワードなし）を開いても、ログイン画面になる", async ({ page }) => {
  // 見つかっている不具合（#87）。直るとこのテストが「失敗するはずが成功した」と知らせるので、この行を外す
  test.fail();
  await page.goto("/search");
  await expectLogin(page);
});

test("T25 ブラウザを閉じて開き直すと、ログインし直しになる", async ({ browser, newUser }) => {
  const user = await newUser("閉じる人");
  // ブラウザを閉じると消える Cookie（期限なし = expires が -1）だけが残り、次に開いたときに引き継がれない
  const { cookies } = await user.page.context().storageState();
  const tokens = cookies.filter((c) => c.name.endsWith("_TOKEN"));
  expect(tokens.map((c) => c.name).sort()).toEqual(["ACCESS_TOKEN", "REFRESH_TOKEN"]);
  expect(tokens.every((c) => c.expires === -1)).toBe(true);

  // 期限のある Cookie だけを引き継いで開き直す
  const reopened = await browser.newContext({
    storageState: { cookies: cookies.filter((c) => c.expires !== -1), origins: [] },
  });
  const page = await reopened.newPage();
  await page.goto("/");
  await expectLogin(page);
  await reopened.close();
});
