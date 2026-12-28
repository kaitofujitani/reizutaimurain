// フォローのボタンの単体テスト（docs/features/f8-follow.md「3.1」）。API はモックにする
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import { usersApi, type FollowState } from "../api/users";
import { renderInRouter } from "../test/render";
import { FollowButton } from "./FollowButton";

vi.mock("../api/users");

beforeEach(() => {
  vi.resetAllMocks();
});

it("押すと「フォロー中」に変わり、押した直後とサーバーの返事の件数を知らせる", async () => {
  vi.mocked(usersApi.follow).mockResolvedValue({ followedByMe: true, followerCount: 8 });
  const onChange = vi.fn<(state: FollowState) => void>();
  renderInRouter(<FollowButton username="sato" followedByMe={false} followerCount={5} onChange={onChange} />);

  await userEvent.click(screen.getByRole("button", { name: "フォロー" }));

  expect(await screen.findByRole("button", { name: "フォロー中" })).toBeInTheDocument();
  expect(usersApi.follow).toHaveBeenCalledWith("sato");
  expect(onChange.mock.calls).toEqual([
    [{ followedByMe: true, followerCount: 6 }],
    [{ followedByMe: true, followerCount: 8 }],
  ]);
});

it("「フォロー中」にマウスを乗せているあいだは「フォロー解除」と出し、押すと解除する", async () => {
  vi.mocked(usersApi.unfollow).mockResolvedValue({ followedByMe: false, followerCount: 4 });
  renderInRouter(<FollowButton username="sato" followedByMe />);
  const button = screen.getByRole("button", { name: "フォロー中" });

  await userEvent.hover(button);
  expect(button).toHaveTextContent("フォロー解除");
  await userEvent.unhover(button);
  expect(button).toHaveTextContent("フォロー中");

  await userEvent.click(button);
  await waitFor(() => expect(button).toHaveTextContent(/^フォロー$/));
  expect(usersApi.unfollow).toHaveBeenCalledWith("sato");
});

it("失敗したら表示と件数を元に戻し、「通信に失敗しました」と出す", async () => {
  vi.mocked(usersApi.follow).mockRejectedValue(new ApiError(500, "エラー"));
  const onChange = vi.fn<(state: FollowState) => void>();
  renderInRouter(<FollowButton username="sato" followedByMe={false} followerCount={5} onChange={onChange} />);

  await userEvent.click(screen.getByRole("button"));

  expect(await screen.findByText("通信に失敗しました")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "フォロー" })).toBeInTheDocument();
  expect(onChange).toHaveBeenLastCalledWith({ followedByMe: false, followerCount: 5 });
});

it("ログインが切れていたら、ログイン画面へ移る", async () => {
  vi.mocked(usersApi.follow).mockRejectedValue(new ApiError(401, "ログインしてください"));
  renderInRouter(<FollowButton username="sato" followedByMe={false} />);

  await userEvent.click(screen.getByRole("button"));

  await waitFor(() => expect(screen.getByTestId("path")).toHaveTextContent("/login"));
});
