// 共通のヘッダーの単体テスト（docs/screens.md「共通：ヘッダー」）。API はモックにする
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { YAMADA } from "../test/factories";
import { renderInRouter } from "../test/render";
import { AppHeader } from "./AppHeader";

vi.mock("../api/auth");

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(authApi.me).mockResolvedValue(YAMADA);
});

it("タイムライン・ユーザー検索・自分のプロフィールへのリンクを出す", async () => {
  renderInRouter(<AppHeader />);

  expect(await screen.findByRole("link", { name: "自分のプロフィール" })).toHaveAttribute("href", "/users/yamada");
  expect(screen.getByRole("link", { name: "ユーザー検索" })).toHaveAttribute("href", "/search");
  expect(screen.getByRole("link", { name: "RaiseTL" })).toHaveAttribute("href", "/");
});

it("ログアウトに失敗しても、ログイン画面へ移る", async () => {
  vi.mocked(authApi.logout).mockRejectedValue(new ApiError(0, "通信エラー"));
  renderInRouter(<AppHeader />);

  await userEvent.click(screen.getByRole("button", { name: "ログアウト" }));

  await waitFor(() => expect(screen.getByTestId("path")).toHaveTextContent("/login"));
  expect(authApi.logout).toHaveBeenCalledTimes(1);
});
