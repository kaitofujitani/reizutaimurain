// 確認画面の単体テスト（docs/screens.md「2.4」）
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ConfirmDialog } from "./ConfirmDialog";

const onConfirm = vi.fn<() => void>();
const onCancel = vi.fn<() => void>();
const show = (open = true) =>
  render(
    <ConfirmDialog open={open} message="この投稿を削除しますか？" confirmLabel="削除" onConfirm={onConfirm} onCancel={onCancel} />,
  );

beforeEach(() => {
  vi.resetAllMocks();
});

it("閉じているときは出さない", () => {
  show(false);
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

it("開くと「キャンセル」が選ばれていて、続けて Enter を押しても実行しない", async () => {
  show();
  expect(screen.getByRole("dialog", { name: "この投稿を削除しますか？" })).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole("button", { name: "キャンセル" })).toHaveFocus());

  await userEvent.keyboard("{Enter}");

  expect(onCancel).toHaveBeenCalledTimes(1);
  expect(onConfirm).not.toHaveBeenCalled();
});

it("「削除」を押したときだけ実行する", async () => {
  show();
  await userEvent.click(screen.getByRole("button", { name: "削除" }));

  expect(onConfirm).toHaveBeenCalledTimes(1);
  expect(onCancel).not.toHaveBeenCalled();
});

it("Esc では実行せずに閉じる", async () => {
  show();
  await userEvent.keyboard("{Escape}");

  expect(onCancel).toHaveBeenCalledTimes(1);
  expect(onConfirm).not.toHaveBeenCalled();
});
