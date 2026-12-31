// 受け入れ基準のシナリオにない、うまくいかないとき・続けて使うときの動き（docs/testing.md「7.3」の R1〜R8）
import { createPost, createPostsByApi, expect, expectLogin, openPost, postCard, test } from "../support/fixtures.ts";

const NETWORK_ERROR = "通信に失敗しました。時間をおいてもう一度お試しください";

test("R1 アクセストークンが切れても、再発行してそのまま使える", async ({ newUser }) => {
  const { page, username } = await newUser("使い続ける人");
  // 5分待つ代わりに、アクセストークンの Cookie だけを消す（サーバーから見ると、期限切れと同じ 401 になる）
  await page.context().clearCookies({ name: "ACCESS_TOKEN" });

  const refreshed = page.waitForResponse((r) => r.url().endsWith("/api/auth/refresh"));
  await createPost(page, `切れたあとの投稿 ${username}`);
  expect((await refreshed).status()).toBe(204);
  await expect(page).toHaveURL("/");
});

test("R2 別のタブでログアウトすると、もとのタブで操作したときにログイン画面になる", async ({ newUser }) => {
  const { page } = await newUser("2つのタブの人");
  const other = await page.context().newPage();
  await other.goto("/");
  await other.getByRole("button", { name: "ログアウト" }).click();
  await expectLogin(other);

  await page.getByRole("button", { name: "最新を読み込む" }).click();
  await expectLogin(page);
});

test("R3 通信に失敗しても書いた本文は消えず、つながったら投稿できる", async ({ newUser }) => {
  const { page, username } = await newUser("電波の悪い人");
  const body = `あとで送れた投稿 ${username}`;
  // 投稿フォームは、ログイン中のユーザーを読み終わると出る。その前に通信を切ると、フォームが出ないままになる
  await expect(page.getByLabel("投稿の本文")).toBeVisible();
  await page.context().setOffline(true);
  await page.getByLabel("投稿の本文").fill(body);
  await page.getByRole("button", { name: "投稿", exact: true }).click();
  await expect(page.getByRole("alert")).toHaveText(NETWORK_ERROR);
  await expect(page.getByLabel("投稿の本文")).toHaveValue(body);

  await page.context().setOffline(false);
  await createPost(page, body);
  await expect(page.getByRole("alert")).toHaveCount(0);
});

test("R4 いいねの通信に失敗したら、表示がもとに戻る", async ({ newUser }) => {
  const { page, username } = await newUser("いいねに失敗する人");
  const body = `いいねできない投稿 ${username}`;
  await createPost(page, body);
  const card = postCard(page, body);

  await page.context().setOffline(true);
  await card.getByRole("button", { name: "いいね", exact: true }).click();
  await expect(page.getByText("通信に失敗しました", { exact: true })).toBeVisible();
  await expect(card.getByRole("button", { name: "いいね", exact: true })).toContainText("♡ 0");
  await page.context().setOffline(false);
});

test("R5 投稿ボタンを続けて押しても、1件だけ投稿される", async ({ newUser }) => {
  const { page, username } = await newUser("連打する人");
  const body = `連打した投稿 ${username}`;
  await page.getByLabel("投稿の本文").fill(body);
  await page.getByRole("button", { name: "投稿", exact: true }).dblclick();
  await expect(postCard(page, body)).toHaveCount(1);

  // 画面の表示だけでなく、保存されたのも1件
  await page.goto(`/users/${username}`);
  await expect(postCard(page, body).first()).toBeVisible();
  await expect(postCard(page, body)).toHaveCount(1);
});

test("R6 「もっと見る」の前に投稿が増えても、続きが重ならず、抜けない", async ({ newUser }) => {
  const { page, username } = await newUser("たくさん投稿する人");
  const bodies = Array.from({ length: 25 }, (_, i) => `連番 ${String(i + 1).padStart(2, "0")} ${username}`);
  await createPostsByApi(page, bodies);

  // 「フォロー中」タブなら、同時に動いているほかのテストの投稿が混ざらない
  await page.goto("/?tab=following");
  const articles = page.getByRole("article");
  await expect(articles).toHaveCount(20);
  await createPostsByApi(page, [`途中で増えた投稿 ${username}`]);

  await page.getByRole("button", { name: "もっと見る" }).click();
  await expect(articles).toHaveCount(25);
  await expect(articles).toContainText(bodies.toReversed());
  await expect(page.getByRole("button", { name: "もっと見る" })).toHaveCount(0);
});

test("R7 ほかの人の新しい投稿は、知らせを押したときだけ一覧に出る", async ({ newUser }) => {
  const a = await newUser("読む人");
  const b = await newUser("投稿する人");
  await b.page.goto(`/users/${b.username}`);
  // 確かめる間隔（60秒）を本当に待たず、ブラウザの時計を進める
  await a.page.clock.install();
  await a.page.reload();
  await expect(a.page.getByRole("button", { name: "最新を読み込む" })).toBeVisible();

  const body = `新しい投稿 ${b.username}`;
  await createPostsByApi(b.page, [body]);
  await a.page.clock.runFor(60_000);
  const notice = a.page.getByRole("button", { name: "新しい投稿があります" });
  await expect(notice).toBeVisible();
  await expect(postCard(a.page, body)).toHaveCount(0);

  await notice.click();
  await expect(postCard(a.page, body)).toBeVisible();
  await expect(notice).toHaveCount(0);
});

test("R8 削除の確認は、キーボードだけで開いて閉じられる", async ({ newUser }) => {
  const { page, username } = await newUser("キーボードの人");
  const body = `キーボードの投稿 ${username}`;
  await createPost(page, body);
  await openPost(page, body);

  const button = page.getByRole("button", { name: "削除" });
  await button.press("Enter");
  const dialog = page.getByRole("dialog", { name: "この投稿を削除しますか？" });
  await expect(dialog).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(dialog).toBeHidden();
  // 閉じたら、もとのボタンから操作を続けられる
  await expect(button).toBeFocused();
  await expect(postCard(page, body)).toBeVisible();
});
