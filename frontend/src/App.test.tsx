// 画面の動きのテスト。fetch を偽のサーバーに差し替え、送った API と画面の表示を確かめる
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { describe, expect, it, vi } from "vitest";
import { App } from "./App";
import type { Me } from "./types";

interface Call {
  method: string;
  path: string;
  body: unknown;
  xsrf: string | undefined;
}

const YAMADA: Me = { username: "yamada", displayName: "山田 太郎", avatarUrl: null, bio: "" };

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const noContent = () => new Response(null, { status: 204 });

/**
 * 偽のサーバー。
 * - access：アクセストークンが有効か。refresh：リフレッシュトークンが有効か
 * - GET /api/me で CSRF のトークン（Cookie XSRF-TOKEN）を渡す
 * override で「METHOD /path」ごとに返事を差し替えられる
 */
function fakeServer(options: { access?: boolean; refresh?: boolean } = {}) {
  const state = { access: options.access ?? false, refresh: options.refresh ?? false };
  const calls: Call[] = [];
  const override: Record<string, (body: unknown) => Response> = {};
  const login = () => {
    state.access = true;
    state.refresh = true;
    document.cookie = "XSRF-TOKEN=after-login";
  };

  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string, init?: RequestInit) => {
      const method = init?.method ?? "GET";
      const body = init?.body ? JSON.parse(String(init.body)) : undefined;
      const xsrf = (init?.headers as Record<string, string> | undefined)?.["X-XSRF-TOKEN"];
      calls.push({ method, path, body, xsrf });
      const key = `${method} ${path}`;
      if (override[key]) return override[key](body);

      if (method !== "GET" && !xsrf) return json(403, { error: "画面を読み込み直してください" });
      switch (key) {
        case "GET /api/me":
          if (!document.cookie.includes("XSRF-TOKEN=")) document.cookie = "XSRF-TOKEN=before-login";
          return state.access ? json(200, YAMADA) : json(401, { error: "ログインしてください" });
        case "POST /api/auth/login": {
          const b = body as { email: string; password: string };
          if (b.email !== "yamada@example.com" || b.password !== "password123") {
            return json(401, { error: "メールアドレスまたはパスワードが違います" });
          }
          login();
          return json(200, YAMADA);
        }
        case "POST /api/auth/signup": {
          const b = body as { username: string; displayName: string };
          login();
          return json(201, { ...YAMADA, username: b.username, displayName: b.displayName });
        }
        case "POST /api/auth/refresh":
          if (!state.refresh) return json(401, { error: "ログインしてください" });
          state.access = true;
          return noContent();
        case "POST /api/auth/logout":
          state.access = false;
          state.refresh = false;
          return noContent();
        default:
          return json(404, { error: "見つかりません" });
      }
    }),
  );
  return { calls, override, state };
}

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

describe("S2 ログイン", () => {
  it("正しいメールアドレスとパスワードでログインすると「ログイン成功」の画面へ移る", async () => {
    const server = fakeServer();
    const user = userEvent.setup();
    renderAt("/login");

    await user.type(screen.getByLabelText("メールアドレス"), "yamada@example.com");
    await user.type(screen.getByLabelText("パスワード"), "password123");
    await user.click(screen.getByRole("button", { name: "ログイン" }));

    expect(await screen.findByRole("heading", { name: "ログイン成功" })).toBeInTheDocument();
    expect(screen.getByText("ようこそ、山田 太郎（@yamada）さん")).toBeInTheDocument();
    // CSRF のトークンを付けて送っている
    const login = server.calls.find((c) => c.path === "/api/auth/login");
    expect(login).toMatchObject({ method: "POST", xsrf: "before-login", body: { email: "yamada@example.com" } });
  });

  it("違っていれば、どちらが違うかは言わずにエラーを出す", async () => {
    fakeServer();
    const user = userEvent.setup();
    renderAt("/login");

    await user.type(screen.getByLabelText("メールアドレス"), "yamada@example.com");
    await user.type(screen.getByLabelText("パスワード"), "wrong-password");
    await user.click(screen.getByRole("button", { name: "ログイン" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("メールアドレスまたはパスワードが違います");
    expect(screen.queryByText("ログイン成功")).not.toBeInTheDocument();
  });

  it("サーバーにつながらなければ、通信の失敗を出す", async () => {
    const server = fakeServer();
    server.override["POST /api/auth/login"] = () => {
      throw new TypeError("Failed to fetch");
    };
    const user = userEvent.setup();
    renderAt("/login");

    await user.type(screen.getByLabelText("メールアドレス"), "yamada@example.com");
    await user.type(screen.getByLabelText("パスワード"), "password123");
    await user.click(screen.getByRole("button", { name: "ログイン" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("通信に失敗しました");
  });

  it("「新規登録はこちら」で登録画面へ移る", async () => {
    fakeServer();
    const user = userEvent.setup();
    renderAt("/login");

    await user.click(screen.getByRole("link", { name: "新規登録はこちら" }));
    expect(await screen.findByRole("button", { name: "登録する" })).toBeInTheDocument();
  });
});

/** S1 の4つの欄を正しい値で埋める */
async function fillSignup(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText("ユーザー名"), "yamada");
  await user.type(screen.getByLabelText("表示名"), "  山田 太郎  ");
  await user.type(screen.getByLabelText("メールアドレス"), "yamada@example.com");
  await user.type(screen.getByLabelText("パスワード"), "password123");
}

describe("S1 ユーザー登録", () => {
  it("登録すると、ログインした状態で「ログイン成功」の画面へ移る。表示名は前後の空白を除いて送る", async () => {
    const server = fakeServer();
    const user = userEvent.setup();
    renderAt("/signup");

    await fillSignup(user);
    await user.click(screen.getByRole("button", { name: "登録する" }));

    expect(await screen.findByRole("heading", { name: "ログイン成功" })).toBeInTheDocument();
    expect(server.calls.find((c) => c.path === "/api/auth/signup")?.body).toEqual({
      username: "yamada",
      displayName: "山田 太郎",
      email: "yamada@example.com",
      password: "password123",
    });
  });

  it("入力欄から離れたときに確かめ、そのあとは入力するたびに確かめ直す", async () => {
    fakeServer();
    const user = userEvent.setup();
    renderAt("/signup");
    const username = screen.getByLabelText("ユーザー名");

    // 打っている途中はまだエラーを出さない
    await user.type(username, "ab");
    expect(screen.queryByText("3〜15文字の英数字と _ で入力してください")).not.toBeInTheDocument();

    await user.tab();
    expect(screen.getByText("3〜15文字の英数字と _ で入力してください")).toBeInTheDocument();
    expect(username).toHaveAttribute("aria-invalid", "true");

    // 直すとすぐに消える
    await user.type(username, "c");
    expect(screen.queryByText("3〜15文字の英数字と _ で入力してください")).not.toBeInTheDocument();
  });

  it("「登録する」を押すと全項目を確かめ、合わなければ送らない", async () => {
    const server = fakeServer();
    const user = userEvent.setup();
    renderAt("/signup");

    await user.click(screen.getByRole("button", { name: "登録する" }));

    expect(screen.getByText("3〜15文字の英数字と _ で入力してください")).toBeInTheDocument();
    expect(screen.getByText("1〜50文字で入力してください")).toBeInTheDocument();
    expect(screen.getByText("メールアドレスの形で入力してください")).toBeInTheDocument();
    expect(screen.getByText("8文字以上で入力してください")).toBeInTheDocument();
    expect(server.calls.some((c) => c.path === "/api/auth/signup")).toBe(false);
  });

  it("ユーザー名・メールアドレスが使われていれば、その欄の下に出す", async () => {
    const server = fakeServer();
    server.override["POST /api/auth/signup"] = () =>
      json(409, { error: "入力に誤りがあります", fields: { username: "すでに使われています" } });
    const user = userEvent.setup();
    renderAt("/signup");

    await fillSignup(user);
    await user.click(screen.getByRole("button", { name: "登録する" }));

    expect(await screen.findByText("すでに使われています")).toBeInTheDocument();
    expect(screen.getByLabelText("ユーザー名")).toHaveAttribute("aria-invalid", "true");
    expect(screen.queryByText("ログイン成功")).not.toBeInTheDocument();
  });
});

describe("ログイン後の画面", () => {
  it("ログインしていなければ（再発行もできなければ）ログイン画面へ移る", async () => {
    const server = fakeServer();
    renderAt("/");

    expect(await screen.findByRole("button", { name: "ログイン" })).toBeInTheDocument();
    expect(server.calls.some((c) => c.path === "/api/auth/refresh")).toBe(true);
  });

  it("アクセストークンが切れていれば、再発行してから呼び直す", async () => {
    const server = fakeServer({ access: false, refresh: true });
    renderAt("/");

    expect(await screen.findByRole("heading", { name: "ログイン成功" })).toBeInTheDocument();
    const paths = server.calls.map((c) => `${c.method} ${c.path}`);
    expect(paths.slice(0, 3)).toEqual(["GET /api/me", "POST /api/auth/refresh", "GET /api/me"]);
  });

  it("ログアウトするとログイン画面へ移る", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/");

    await user.click(await screen.findByRole("button", { name: "ログアウト" }));

    await waitFor(() => expect(screen.getByRole("button", { name: "ログイン" })).toBeInTheDocument());
    expect(server.state.access).toBe(false);
  });
});
