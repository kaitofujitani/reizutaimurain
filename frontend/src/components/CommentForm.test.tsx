// コメントの入力欄の単体テスト（docs/features/f5-comment.md「3.1」）。API はモックにする
import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import { commentsApi } from "../api/comments";
import { YAMADA, makeComment } from "../test/factories";
import type { Comment } from "../types";
import { CommentForm } from "./CommentForm";

vi.mock("../api/comments");

const onCommented = vi.fn<(comment: Comment) => void>();
const onUnauthorized = vi.fn<() => void>();
const body = () => screen.getByRole("textbox", { name: "コメントの本文" });
const send = () => screen.getByRole("button", { name: "送信" });

beforeEach(() => {
  vi.resetAllMocks();
  render(<CommentForm me={YAMADA} postId={10} onCommented={onCommented} onUnauthorized={onUnauthorized} />);
});

it("空・空白だけ・281文字では送れず、280文字なら送れる", () => {
  expect(send()).toBeDisabled();
  fireEvent.change(body(), { target: { value: "  " } });
  expect(send()).toBeDisabled();
  fireEvent.change(body(), { target: { value: "あ".repeat(281) } });
  expect(send()).toBeDisabled();
  fireEvent.change(body(), { target: { value: "あ".repeat(280) } });
  expect(send()).toBeEnabled();
});

it("送れたら親に知らせ、入力欄を空に戻す", async () => {
  const comment = makeComment();
  vi.mocked(commentsApi.create).mockResolvedValue(comment);
  await userEvent.type(body(), "コメント");
  await userEvent.click(send());

  expect(commentsApi.create).toHaveBeenCalledWith(10, "コメント");
  expect(onCommented).toHaveBeenCalledWith(comment);
  expect(body()).toHaveValue("");
});

it("失敗したら理由を出し、入力は残す", async () => {
  vi.mocked(commentsApi.create).mockRejectedValue(new ApiError(404, "この投稿は削除されました"));
  await userEvent.type(body(), "コメント");
  await userEvent.click(send());

  expect(await screen.findByRole("alert")).toHaveTextContent("この投稿は削除されました");
  expect(body()).toHaveValue("コメント");
});

it("ログインが切れていたら、親に知らせる", async () => {
  vi.mocked(commentsApi.create).mockRejectedValue(new ApiError(401, "ログインしてください"));
  await userEvent.type(body(), "コメント");
  await userEvent.click(send());

  expect(onUnauthorized).toHaveBeenCalledTimes(1);
});
