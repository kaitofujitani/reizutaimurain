// コメント1件の表示の単体テスト（docs/screens.md「2.4」）
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, it, vi } from "vitest";
import { makeComment } from "../test/factories";
import { renderInRouter } from "../test/render";
import type { Comment } from "../types";
import { CommentItem } from "./CommentItem";

it("本文は文字のまま出し、名前はプロフィールへのリンクにする。他人のコメントには「削除」を出さない", () => {
  renderInRouter(<CommentItem comment={makeComment({ body: "<i>x</i>" })} onDelete={vi.fn<(comment: Comment) => void>()} deleting={false} />);

  expect(screen.getByText("<i>x</i>")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "佐藤 花子 @sato" })).toHaveAttribute("href", "/users/sato");
  expect(screen.queryByRole("button", { name: "削除" })).not.toBeInTheDocument();
});

it("自分のコメントの「削除」を押すと、そのコメントを親に渡す", async () => {
  const comment = makeComment({ mine: true });
  const onDelete = vi.fn<(comment: Comment) => void>();
  renderInRouter(<CommentItem comment={comment} onDelete={onDelete} deleting={false} />);

  await userEvent.click(screen.getByRole("button", { name: "削除" }));

  expect(onDelete).toHaveBeenCalledWith(comment);
});

it("削除しているあいだは「削除」を押せない", () => {
  renderInRouter(<CommentItem comment={makeComment({ mine: true })} onDelete={vi.fn<(comment: Comment) => void>()} deleting />);

  expect(screen.getByRole("button", { name: "削除" })).toBeDisabled();
});
