// F2 タイムライン・F3 投稿（受け入れ基準 T6・T7・T12・T13・T19・T20・T22・T23）
import { callApi, createPost, expect, openPost, postCard, test } from "../support/fixtures.ts";

test("T6 投稿すると、「すべて」タブの一番上に表示される", async ({ newUser }) => {
  const { page, username } = await newUser("投稿する人");
  await createPost(page, `1つ目の投稿 ${username}`);
  await createPost(page, `2つ目の投稿 ${username}`);

  // 読み込み直しても（サーバーに保存されたものでも）新しい順
  await page.reload();
  await expect(page.getByRole("article").filter({ hasText: username })).toContainText([
    `2つ目の投稿 ${username}`,
    `1つ目の投稿 ${username}`,
  ]);
});

test("T7 空・281文字では投稿できない", async ({ newUser }) => {
  const { page } = await newUser("文字数の人");
  const body = page.getByLabel("投稿の本文");
  const submit = page.getByRole("button", { name: "投稿", exact: true });

  await expect(submit).toBeDisabled();
  await body.fill(" \n ");
  await expect(submit).toBeDisabled();
  await body.fill("あ".repeat(281));
  await expect(page.getByText("281/280")).toBeVisible();
  await expect(submit).toBeDisabled();
  await body.fill("あ".repeat(280));
  await expect(submit).toBeEnabled();
});

test("T12 自分の投稿を削除する。キャンセルなら消えない", async ({ newUser }) => {
  const { page, username } = await newUser("削除する人");
  const body = `消す投稿 ${username}`;
  await createPost(page, body);
  const path = await openPost(page, body);

  const dialog = page.getByRole("dialog", { name: "この投稿を削除しますか？" });
  await page.getByRole("button", { name: "削除" }).click();
  await dialog.getByRole("button", { name: "キャンセル" }).click();
  await expect(dialog).toBeHidden();
  await expect(postCard(page, body)).toBeVisible();

  await page.getByRole("button", { name: "削除" }).click();
  await dialog.getByRole("button", { name: "削除" }).click();
  await expect(page).toHaveURL("/");
  await expect(page.getByRole("button", { name: "最新を読み込む" })).toBeVisible();
  await expect(postCard(page, body)).toHaveCount(0);

  await page.goto(path);
  await expect(page.getByRole("alert")).toHaveText("この投稿は削除されました");
});

test("T13・T23 他人の投稿・コメントは、編集も削除もできない", async ({ newUser }) => {
  const a = await newUser("書いた人");
  const b = await newUser("見る人");
  const body = `Aの投稿 ${a.username}`;
  await createPost(a.page, body);
  const path = await openPost(a.page, body);
  const created = a.page.waitForResponse((r) => r.request().method() === "POST" && r.url().endsWith("/comments"));
  await a.page.getByLabel("コメントの本文").fill("Aのコメント");
  await a.page.getByRole("button", { name: "送信" }).click();
  const comment = (await (await created).json()) as { id: number };

  await b.page.goto(path);
  await expect(b.page.getByText("Aのコメント")).toBeVisible();
  await expect(b.page.getByRole("button", { name: "編集" })).toHaveCount(0);
  await expect(b.page.getByRole("button", { name: "削除" })).toHaveCount(0);

  // ボタンを使わず、API を直接呼んでも断られる
  expect(await callApi(b.page, "PATCH", `/api${path}`, { body: "書き換え" })).toBe(403);
  expect(await callApi(b.page, "DELETE", `/api${path}`)).toBe(403);
  expect(await callApi(b.page, "DELETE", `/api/comments/${comment.id}`)).toBe(403);
  await b.page.reload();
  await expect(postCard(b.page, body)).toBeVisible();
  await expect(b.page.getByText("Aのコメント")).toBeVisible();
});

test("T19 HTML を書いても、文字のまま表示される", async ({ newUser }) => {
  const { page, username } = await newUser("タグを書く人");
  const body = `<b>太字</b> ${username}`;
  await createPost(page, body);
  await expect(postCard(page, body)).toBeVisible();
  await expect(postCard(page, body).locator("b")).toHaveCount(0);
});

test("T20 インプレッション数とリツイートは、どの画面にもない", async ({ newUser }) => {
  const { page, username } = await newUser("見て回る人");
  const body = `見て回る投稿 ${username}`;
  await createPost(page, body);
  const post = await openPost(page, body);
  const profile = `/users/${username}`;
  for (const path of ["/", post, profile, `${profile}/following`, "/settings/profile", `/search?q=${username}`]) {
    await page.goto(path);
    await expect(page.getByRole("button", { name: "ログアウト" })).toBeVisible();
    await expect(page.getByLabel("読み込み中")).toHaveCount(0);
    await expect(page.locator("body")).not.toContainText(/インプレッション|リツイート|リポスト|表示回数/);
  }
});

test("T22 編集すると「（編集済み）」と出て、タイムラインの位置は変わらない", async ({ newUser }) => {
  const { page, username } = await newUser("編集する人");
  const before = `編集前 ${username}`;
  const after = `編集後 ${username}`;
  const newer = `あとの投稿 ${username}`;
  await createPost(page, before);
  await createPost(page, newer);
  await openPost(page, before);

  await page.getByRole("button", { name: "編集" }).click();
  const dialog = page.getByRole("dialog", { name: "投稿を編集" });
  await expect(dialog.getByLabel("投稿の本文")).toHaveValue(before);
  await dialog.getByLabel("投稿の本文").fill(after);
  await dialog.getByRole("button", { name: "保存" }).click();
  await expect(dialog).toBeHidden();
  await expect(postCard(page, after)).toContainText("（編集済み）");

  await page.goto("/");
  await expect(page.getByRole("article").filter({ hasText: username })).toContainText([newer, after]);
  await expect(postCard(page, after)).toContainText("（編集済み）");
});
