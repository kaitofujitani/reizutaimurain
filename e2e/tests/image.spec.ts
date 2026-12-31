// F4 画像投稿（受け入れ基準 T8・T9）
import { expect, postCard, test } from "../support/fixtures.ts";
import { png } from "../support/images.ts";

test("T8 画像を4枚付けて投稿する。5枚目は選べない", async ({ newUser }) => {
  const { page, username } = await newUser("画像の人");
  const picker = page.getByLabel("画像を選ぶ");
  const previews = page.getByRole("list", { name: "選んだ画像" }).getByRole("listitem");

  await picker.setInputFiles([1, 2, 3, 4, 5].map((n) => png(`${n}.png`)));
  await expect(page.getByRole("alert")).toHaveText("画像は4枚まで付けられます");
  await expect(previews).toHaveCount(4);
  await expect(page.getByRole("button", { name: "画像", exact: true })).toBeDisabled();

  const body = `画像4枚 ${username}`;
  await page.getByLabel("投稿の本文").fill(body);
  await page.getByRole("button", { name: "投稿", exact: true }).click();
  await expect(previews).toHaveCount(0);

  // 読み込み直して、保存された画像が本当に表示される（読み込みに失敗すると幅が 0 になる）
  await page.reload();
  const images = postCard(page, body).getByRole("button", { name: /を拡大する$/ }).locator("img");
  await expect(images).toHaveCount(4);
  for (const image of await images.all()) {
    await image.scrollIntoViewIfNeeded();
    await expect.poll(() => image.evaluate((el: HTMLImageElement) => el.naturalWidth)).toBeGreaterThan(0);
  }
});

test("T9 決めた形式以外・5MB を超える画像は付けられない", async ({ newUser }) => {
  const { page } = await newUser("画像を断られる人");
  const message = "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください";
  const picker = page.getByLabel("画像を選ぶ");
  const tooBig = { name: "big.png", mimeType: "image/png", buffer: Buffer.alloc(5 * 1024 * 1024 + 1) };
  const text = { name: "memo.txt", mimeType: "text/plain", buffer: Buffer.from("memo") };

  for (const file of [text, tooBig]) {
    await picker.setInputFiles(png("ok.png"));
    await expect(page.getByRole("alert")).toHaveCount(0);
    await picker.setInputFiles(file);
    await expect(page.getByRole("alert")).toHaveText(message);
    await expect(page.getByRole("list", { name: "選んだ画像" }).getByRole("listitem")).toHaveCount(1);
    await page.getByRole("button", { name: "画像 1 を外す" }).click();
  }
});
