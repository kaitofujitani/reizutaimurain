// 投稿フォームの単体テスト（docs/features/f3-post.md「3.1」・f4-image.md「4. 入力のルール」）。API はモックにする
import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import { YAMADA, makePost } from "../test/factories";
import type { Post } from "../types";
import { PostForm } from "./PostForm";

vi.mock("../api/posts");

const onPosted = vi.fn<(post: Post) => void>();
const onUnauthorized = vi.fn<() => void>();
const body = () => screen.getByRole("textbox", { name: "投稿の本文" });
const submit = () => screen.getByRole("button", { name: "投稿" });
const png = (name: string) => new File(["x"], name, { type: "image/png" });
const pick = (...files: File[]) => fireEvent.change(screen.getByLabelText("画像を選ぶ"), { target: { files } });

beforeEach(() => {
  vi.resetAllMocks();
  // jsdom にはプレビュー用の URL を作る機能がない
  let next = 0;
  URL.createObjectURL = vi.fn<typeof URL.createObjectURL>(() => `blob:${++next}`);
  URL.revokeObjectURL = vi.fn<typeof URL.revokeObjectURL>();
  render(<PostForm me={YAMADA} onPosted={onPosted} onUnauthorized={onUnauthorized} />);
});

it.each([
  ["空", "", "0/280", false],
  ["空白と改行だけ", " \n　", "3/280", false],
  ["280文字", "あ".repeat(280), "280/280", true],
  ["281文字", "あ".repeat(281), "281/280", false],
])("本文が%sのとき、文字数と「投稿」を押せるか", (_, text, count, enabled) => {
  fireEvent.change(body(), { target: { value: text } });

  expect(screen.getByText(count)).toBeInTheDocument();
  expect((submit() as HTMLButtonElement).disabled).toBe(!enabled);
});

it("投稿できたら親に知らせ、本文と画像を空に戻す", async () => {
  const post = makePost();
  const image = png("a.png");
  vi.mocked(postsApi.create).mockResolvedValue(post);
  await userEvent.type(body(), "こんにちは");
  pick(image);

  await userEvent.click(submit());

  expect(postsApi.create).toHaveBeenCalledWith("こんにちは", [image]);
  expect(onPosted).toHaveBeenCalledWith(post);
  expect(body()).toHaveValue("");
  expect(screen.queryByRole("img")).not.toBeInTheDocument();
  // プレビュー用の URL を手放す
  expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:1");
});

it("送っているあいだは「投稿」を押せない", async () => {
  vi.mocked(postsApi.create).mockReturnValue(new Promise(() => undefined));
  await userEvent.type(body(), "こんにちは");
  await userEvent.click(submit());

  expect(submit()).toBeDisabled();
});

it("失敗したら理由を出し、入力は残す", async () => {
  vi.mocked(postsApi.create).mockRejectedValue(new ApiError(400, "サーバーの理由"));
  await userEvent.type(body(), "こんにちは");
  await userEvent.click(submit());

  expect(await screen.findByRole("alert")).toHaveTextContent("サーバーの理由");
  expect(body()).toHaveValue("こんにちは");
  expect(onPosted).not.toHaveBeenCalled();
});

it("ログインが切れていたら、親に知らせる", async () => {
  vi.mocked(postsApi.create).mockRejectedValue(new ApiError(401, "ログインしてください"));
  await userEvent.type(body(), "こんにちは");
  await userEvent.click(submit());

  expect(onUnauthorized).toHaveBeenCalledTimes(1);
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});

it("画像は4枚まで付け、5枚目は理由を出して付けない", () => {
  pick(...["1", "2", "3", "4", "5"].map((n) => png(`${n}.png`)));

  expect(screen.getAllByRole("img")).toHaveLength(4);
  expect(screen.getByRole("alert")).toHaveTextContent("画像は4枚まで付けられます");
  expect(screen.getByRole("button", { name: /画像$/ })).toBeDisabled();
});

it("決めた形式でないファイルは、理由を出して付けない", () => {
  pick(new File(["x"], "a.svg", { type: "image/svg+xml" }));

  expect(screen.getByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP");
  expect(screen.queryByRole("img")).not.toBeInTheDocument();
});

it("外した画像は送らない", async () => {
  const [a, b] = [png("a.png"), png("b.png")];
  vi.mocked(postsApi.create).mockResolvedValue(makePost());
  pick(a, b);

  await userEvent.click(screen.getByRole("button", { name: "画像 1 を外す" }));
  await userEvent.type(body(), "本文");
  await userEvent.click(submit());

  expect(postsApi.create).toHaveBeenCalledWith("本文", [b]);
});
