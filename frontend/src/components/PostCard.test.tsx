// 投稿1件の表示の単体テスト（docs/screens.md「共通：投稿の表示」）
import { screen } from "@testing-library/react";
import { expect, it } from "vitest";
import { makePost } from "../test/factories";
import { renderInRouter } from "../test/render";
import { PostCard } from "./PostCard";

it("投稿者・本文・コメント数・いいね数を出し、名前はプロフィール、本文は投稿詳細へのリンクにする", () => {
  renderInRouter(<PostCard post={makePost({ id: 10, commentCount: 2, likeCount: 3, likedByMe: true })} />);

  expect(screen.getByRole("link", { name: "佐藤 花子 @sato" })).toHaveAttribute("href", "/users/sato");
  expect(screen.getByRole("link", { name: "こんにちは" })).toHaveAttribute("href", "/posts/10");
  expect(screen.getByText("コメント 2件")).toBeInTheDocument();
  expect(screen.getByText("いいね 3件（いいね済み）")).toBeInTheDocument();
});

it("本文の HTML は、タグとして解釈せず文字のまま出す", () => {
  const { container } = renderInRouter(<PostCard post={makePost({ body: "<b>太字</b>" })} />);

  expect(screen.getByText("<b>太字</b>")).toBeInTheDocument();
  expect(container.querySelector("b")).toBeNull();
});

it("編集した投稿にだけ「（編集済み）」と出す", () => {
  const { unmount } = renderInRouter(<PostCard post={makePost()} />);
  expect(screen.queryByText(/編集済み/)).not.toBeInTheDocument();
  unmount();

  renderInRouter(<PostCard post={makePost({ editedAt: "2026-12-12T00:00:00Z" })} />);
  expect(screen.getByText(/編集済み/)).toBeInTheDocument();
});

it("詳細の表示では、本文をリンクにせず、正確な日時とボタンを出す", () => {
  renderInRouter(<PostCard post={makePost()} detail actions={<button type="button">編集</button>} />);

  expect(screen.queryByRole("link", { name: "こんにちは" })).not.toBeInTheDocument();
  // UTC の 1:00 は日本時間の 10:00
  expect(screen.getByText("2026/12/11 10:00")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "編集" })).toBeInTheDocument();
});
