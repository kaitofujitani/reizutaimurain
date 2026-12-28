// 投稿の画像の表示の単体テスト（docs/features/f4-image.md「5. 表示の決まり」）
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, it } from "vitest";
import { PostImages } from "./PostImages";

const images = [1, 2, 3].map((position) => ({ url: `https://example.com/${position}.png`, position }));

it("画像がなければ何も出さない", () => {
  const { container } = render(<PostImages images={[]} />);
  expect(container).toBeEmptyDOMElement();
});

it("渡された順に並べ、何枚目かを読み上げ用に付ける", () => {
  render(<PostImages images={images} />);

  expect(screen.getAllByRole("img").map((img) => [img.getAttribute("alt"), img.getAttribute("src")])).toEqual([
    ["投稿の画像 1/3", "https://example.com/1.png"],
    ["投稿の画像 2/3", "https://example.com/2.png"],
    ["投稿の画像 3/3", "https://example.com/3.png"],
  ]);
});

it("押した画像を大きく表示し、「閉じる」で閉じる", async () => {
  render(<PostImages images={images} />);

  await userEvent.click(screen.getByRole("button", { name: "投稿の画像 2/3を拡大する" }));
  const dialog = await screen.findByRole("dialog", { name: "投稿の画像 2/3" });
  expect(within(dialog).getByRole("img")).toHaveAttribute("src", "https://example.com/2.png");

  await userEvent.click(within(dialog).getByRole("button", { name: "閉じる" }));
  await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
});
