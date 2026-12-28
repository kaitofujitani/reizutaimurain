// いいねのボタンの単体テスト（docs/features/f6-like.md）。API はモックにする
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import { likesApi, type LikeState } from "../api/likes";
import { makePost } from "../test/factories";
import { renderInRouter } from "../test/render";
import { LikeButton } from "./LikeButton";

vi.mock("../api/likes");

beforeEach(() => {
  vi.resetAllMocks();
});

it("押すと返事を待たずに ♥ と +1 に変わり、返事が来たらサーバーの数に合わせる", async () => {
  let reply!: (state: LikeState) => void;
  vi.mocked(likesApi.like).mockReturnValue(new Promise((resolve) => (reply = resolve)));
  renderInRouter(<LikeButton post={makePost({ id: 10, likeCount: 3 })} />);

  await userEvent.click(screen.getByRole("button", { name: "いいね" }));
  expect(screen.getByText("♥ 4")).toBeInTheDocument();

  // そのあいだに、ほかの人もいいねしていた
  reply({ likeCount: 6, likedByMe: true });
  expect(await screen.findByText("♥ 6")).toBeInTheDocument();
  expect(likesApi.like).toHaveBeenCalledWith(10);
});

it("いいね済みなら、押すと取り消す", async () => {
  vi.mocked(likesApi.unlike).mockResolvedValue({ likeCount: 2, likedByMe: false });
  renderInRouter(<LikeButton post={makePost({ likeCount: 3, likedByMe: true })} />);

  await userEvent.click(screen.getByRole("button", { name: "いいねを取り消す" }));

  expect(await screen.findByText("♡ 2")).toBeInTheDocument();
  expect(likesApi.like).not.toHaveBeenCalled();
});

it("送っているあいだに押しても、もう一度は送らない", async () => {
  vi.mocked(likesApi.like).mockReturnValue(new Promise(() => undefined));
  renderInRouter(<LikeButton post={makePost()} />);

  await userEvent.click(screen.getByRole("button"));
  await userEvent.click(screen.getByRole("button"));

  expect(likesApi.like).toHaveBeenCalledTimes(1);
  expect(likesApi.unlike).not.toHaveBeenCalled();
});

it("失敗したら元に戻し、「通信に失敗しました」と出す", async () => {
  vi.mocked(likesApi.like).mockRejectedValue(new ApiError(0, "通信エラー"));
  renderInRouter(<LikeButton post={makePost({ likeCount: 3 })} />);

  await userEvent.click(screen.getByRole("button"));

  expect(await screen.findByText("通信に失敗しました")).toBeInTheDocument();
  expect(screen.getByText("♡ 3")).toBeInTheDocument();
});

it("ログインが切れていたら、ログイン画面へ移る", async () => {
  vi.mocked(likesApi.like).mockRejectedValue(new ApiError(401, "ログインしてください"));
  renderInRouter(<LikeButton post={makePost()} />);

  await userEvent.click(screen.getByRole("button"));

  await waitFor(() => expect(screen.getByTestId("path")).toHaveTextContent("/login"));
});
