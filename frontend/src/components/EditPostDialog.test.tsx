// 投稿の編集のモーダルの単体テスト（docs/features/f3-post.md「3.3」）。API はモックにする
import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import { makePost } from "../test/factories";
import type { Post } from "../types";
import { EditPostDialog } from "./EditPostDialog";

vi.mock("../api/posts");

const onClose = vi.fn<() => void>();
const onSaved = vi.fn<(post: Post) => void>();
const onUnauthorized = vi.fn<() => void>();
const body = () => screen.getByRole("textbox", { name: "投稿の本文" });
const save = () => screen.getByRole("button", { name: "保存" });
const write = (value: string) => fireEvent.change(body(), { target: { value } });

beforeEach(() => {
  vi.resetAllMocks();
  render(
    <EditPostDialog post={makePost({ id: 10, body: "前の本文" })} onClose={onClose} onSaved={onSaved} onUnauthorized={onUnauthorized} />,
  );
});

it("今の本文が入った状態で開き、保存すると変えたあとの投稿を親に渡す", async () => {
  const saved = makePost({ body: "新しい本文" });
  vi.mocked(postsApi.update).mockResolvedValue(saved);
  expect(body()).toHaveValue("前の本文");

  write("新しい本文");
  await userEvent.click(save());

  expect(postsApi.update).toHaveBeenCalledWith(10, "新しい本文");
  expect(onSaved).toHaveBeenCalledWith(saved);
});

it("本文を変えずに保存したら、送らずに閉じる", async () => {
  await userEvent.click(save());

  expect(onClose).toHaveBeenCalledTimes(1);
  expect(postsApi.update).not.toHaveBeenCalled();
});

it("空・281文字では保存できない", () => {
  write(" ");
  expect(save()).toBeDisabled();
  write("あ".repeat(281));
  expect(save()).toBeDisabled();
  write("あ".repeat(280));
  expect(save()).toBeEnabled();
});

it("「キャンセル」と Esc では、保存せずに閉じる", async () => {
  write("途中の本文");
  await userEvent.click(screen.getByRole("button", { name: "キャンセル" }));
  await userEvent.type(body(), "{Escape}");

  expect(onClose).toHaveBeenCalledTimes(2);
  expect(postsApi.update).not.toHaveBeenCalled();
});

it("失敗したら理由を出し、入力を残してもう一度保存できる", async () => {
  vi.mocked(postsApi.update).mockRejectedValue(new ApiError(404, "この投稿は削除されました"));
  write("新しい本文");
  await userEvent.click(save());

  expect(await screen.findByRole("alert")).toHaveTextContent("この投稿は削除されました");
  expect(body()).toHaveValue("新しい本文");
  expect(save()).toBeEnabled();
});

it("ログインが切れていたら、親に知らせる", async () => {
  vi.mocked(postsApi.update).mockRejectedValue(new ApiError(401, "ログインしてください"));
  write("新しい本文");
  await userEvent.click(save());

  expect(onUnauthorized).toHaveBeenCalledTimes(1);
});
