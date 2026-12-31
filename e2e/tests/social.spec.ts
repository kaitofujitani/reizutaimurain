// F5 コメント・F6 いいね・F7 プロフィール・F8 フォロー・F9 検索（受け入れ基準 T10・T11・T14〜T18・T24）
import { createPost, expect, openPost, postCard, test, waitForSave, type User } from "../support/fixtures.ts";
import { png } from "../support/images.ts";

/** プロフィールの「N フォロワー」などの件数 */
async function expectCount(user: User, username: string, kind: "フォロー中" | "フォロワー", count: number) {
  await user.page.goto(`/users/${username}`);
  await expect(user.page.getByRole("link", { name: new RegExp(`${kind}$`) })).toHaveText(`${count} ${kind}`);
}

test("T10 いいねすると数が1増え、もう一度押すと1減る", async ({ newUser }) => {
  const a = await newUser("書いた人");
  const b = await newUser("いいねする人");
  const body = `いいねされる投稿 ${a.username}`;
  await createPost(a.page, body);
  const path = await openPost(a.page, body);

  await b.page.goto(path);
  const card = postCard(b.page, body);
  await expect(card).toContainText("いいね 0件");
  await waitForSave(b.page, "/like", () => card.getByRole("button", { name: "いいね", exact: true }).click());
  await expect(card).toContainText("いいね 1件（いいね済み）");
  await expect(card.getByRole("button", { name: "いいねを取り消す" })).toContainText("♥ 1");

  // A の画面でも増えている
  await a.page.reload();
  await expect(postCard(a.page, body)).toContainText("いいね 1件");

  await b.page.reload();
  await card.getByRole("button", { name: "いいねを取り消す" }).click();
  await expect(card.getByRole("button", { name: "いいね", exact: true })).toContainText("♡ 0");
  await expect(card).not.toContainText("いいね済み");
});

test("T11 他人の投稿にコメントすると、一覧に出てコメント数が1増える", async ({ newUser }) => {
  const a = await newUser("書いた人");
  const b = await newUser("コメントする人");
  const body = `コメントされる投稿 ${a.username}`;
  await createPost(a.page, body);
  const path = await openPost(a.page, body);

  await b.page.goto(path);
  await expect(postCard(b.page, body)).toContainText("コメント 0件");
  await b.page.getByLabel("コメントの本文").fill("Bのコメント");
  await b.page.getByRole("button", { name: "送信" }).click();
  await expect(postCard(b.page, body)).toContainText("コメント 1件");

  await a.page.reload();
  await expect(a.page.getByRole("list", { name: "コメント" }).getByRole("listitem")).toContainText(["Bのコメント"]);
  await expect(postCard(a.page, body)).toContainText("コメント 1件");
});

test("T14 ユーザー名の一部で見つかり、表示名では見つからない", async ({ newUser }) => {
  const a = await newUser("探す人");
  const b = await newUser("探される花子");
  await a.page.getByRole("link", { name: "ユーザー検索" }).click();
  const input = a.page.getByLabel("ユーザー名で検索");

  await input.fill(b.username.slice(2));
  await a.page.getByRole("button", { name: "検索", exact: true }).click();
  await expect(a.page.getByRole("list", { name: "検索結果" }).getByRole("listitem")).toContainText([`@${b.username}`]);

  await input.fill(b.displayName);
  await a.page.getByRole("button", { name: "検索", exact: true }).click();
  await expect(a.page.getByText(`「${b.displayName}」に一致するユーザーは見つかりませんでした`)).toBeVisible();
});

test("T15・T16・T24 名前からプロフィールを開いてフォローし、解除する", async ({ newUser }) => {
  const a = await newUser("フォローする人");
  const b = await newUser("フォローされる人");
  const body = `Bの投稿 ${b.username}`;
  await createPost(b.page, body);

  // T24：タイムラインの投稿の名前から、プロフィールを開く
  await a.page.getByRole("button", { name: "最新を読み込む" }).click();
  await postCard(a.page, body).getByRole("link", { name: new RegExp(`@${b.username}`) }).click();
  await expect(a.page).toHaveURL(`/users/${b.username}`);

  // T15：フォローすると、件数が増え、「フォロー中」タブに出る
  await waitForSave(a.page, "/follow", () => a.page.getByRole("button", { name: "フォロー", exact: true }).click());
  await expect(a.page.getByRole("link", { name: /フォロワー$/ })).toHaveText("1 フォロワー");
  await expectCount(a, b.username, "フォロワー", 1);
  await expectCount(a, a.username, "フォロー中", 1);
  await a.page.goto("/?tab=following");
  await expect(postCard(a.page, body)).toBeVisible();

  // T16：解除すると、件数が減り、「フォロー中」タブから消える
  await a.page.goto(`/users/${b.username}`);
  await waitForSave(a.page, "/follow", () => a.page.getByRole("button", { name: /^フォロー(中|解除)$/ }).click());
  await expect(a.page.getByRole("link", { name: /フォロワー$/ })).toHaveText("0 フォロワー");
  await expectCount(a, b.username, "フォロワー", 0);
  await expectCount(a, a.username, "フォロー中", 0);
  await a.page.goto("/?tab=following");
  await expect(a.page.getByText("まだ投稿がありません。ユーザーを検索してフォローしてみましょう")).toBeVisible();
});

test("T24 コメントの名前からも、プロフィールが開く", async ({ newUser }) => {
  const a = await newUser("書いた人");
  const b = await newUser("コメントした人");
  const body = `名前を押す投稿 ${a.username}`;
  await createPost(a.page, body);
  const path = await openPost(a.page, body);
  await b.page.goto(path);
  await b.page.getByLabel("コメントの本文").fill("名前を押してね");
  await b.page.getByRole("button", { name: "送信" }).click();
  // 入力欄に残った同じ文字に当たらないよう、一覧の中で待つ
  await expect(b.page.getByRole("list", { name: "コメント" }).getByRole("listitem")).toContainText(["名前を押してね"]);

  await a.page.reload();
  await a.page
    .getByRole("list", { name: "コメント" })
    .getByRole("link", { name: new RegExp(`@${b.username}`) })
    .click();
  await expect(a.page).toHaveURL(`/users/${b.username}`);
  await expect(a.page.getByRole("button", { name: "フォロー", exact: true })).toBeVisible();
});

test("T17・T18 自分のプロフィールを開き、表示名・自己紹介・アイコンを変える", async ({ newUser }) => {
  const { page, username } = await newUser("変える前の名前");
  const body = `アイコンの投稿 ${username}`;
  await createPost(page, body);

  await page.getByRole("link", { name: "自分のプロフィール" }).click();
  await expect(page.getByRole("heading", { name: "変える前の名前" })).toBeVisible();
  await expect(page.getByRole("button", { name: /^フォロー/ })).toHaveCount(0);

  await page.getByRole("link", { name: "編集" }).click();
  await page.getByLabel("表示名").fill("変えた後の名前");
  await page.getByLabel("自己紹介").fill("自己紹介を書きました");
  await page.getByLabel("アイコンの画像を選ぶ").setInputFiles(png("icon.png"));
  await page.getByRole("button", { name: "保存" }).click();

  await expect(page).toHaveURL(`/users/${username}`);
  await expect(page.getByRole("heading", { name: "変えた後の名前" })).toBeVisible();
  await expect(page.getByText("自己紹介を書きました")).toBeVisible();

  // 過去の投稿の表示名とアイコンにも反映される
  await page.goto("/");
  await expect(postCard(page, body)).toContainText("変えた後の名前");
  const icon = postCard(page, body).locator("img").first();
  await expect.poll(() => icon.evaluate((el: HTMLImageElement) => el.naturalWidth)).toBeGreaterThan(0);
});
