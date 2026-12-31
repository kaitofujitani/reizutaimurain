// 画面の動きのテスト。fetch を偽のサーバーに差し替え、送った API と画面の表示を確かめる
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, useLocation } from "react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { App } from "./App";
import { NEW_POSTS_CHECK_INTERVAL_MS } from "./pages/TimelinePage";
import type { Comment, Me, Page, Post, UserProfile, UserSummary } from "./types";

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
const emptyPage: Page<Post> = { items: [], nextCursor: null };

let nextPostId = 1000;

/** テスト用の投稿 */
function makePost(overrides: Partial<Post> = {}): Post {
  return {
    id: nextPostId++,
    author: { username: "sato", displayName: "佐藤 花子", avatarUrl: null },
    body: "こんにちは",
    images: [],
    commentCount: 0,
    likeCount: 0,
    likedByMe: false,
    mine: false,
    createdAt: new Date(Date.now() - 5 * 60 * 1000).toISOString(),
    editedAt: null,
    ...overrides,
  };
}

/** FormData を項目名と値にする。画像（images）は何枚でも送れるので、いつも配列にする */
function formFields(form: FormData): Record<string, FormDataEntryValue | FormDataEntryValue[]> {
  const fields: Record<string, FormDataEntryValue | FormDataEntryValue[]> = {};
  for (const key of new Set(form.keys())) {
    fields[key] = key === "images" ? form.getAll(key) : (form.get(key) as FormDataEntryValue);
  }
  return fields;
}

/**
 * 偽のサーバー。
 * - access：アクセストークンが有効か。refresh：リフレッシュトークンが有効か
 * - GET /api/me で CSRF のトークン（Cookie XSRF-TOKEN）を渡す
 * override で「METHOD /path」ごとに返事を差し替えられる
 */
function fakeServer(options: { access?: boolean; refresh?: boolean } = {}) {
  const state = { access: options.access ?? false, refresh: options.refresh ?? false };
  const calls: Call[] = [];
  const override: Record<string, (body: unknown) => Response | Promise<Response>> = {};
  const login = () => {
    state.access = true;
    state.refresh = true;
    document.cookie = "XSRF-TOKEN=after-login";
  };

  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string, init?: RequestInit) => {
      const method = init?.method ?? "GET";
      // 投稿は multipart/form-data（FormData）、ほかは JSON で送ってくる
      const body =
        init?.body instanceof FormData
          ? formFields(init.body)
          : init?.body
            ? JSON.parse(String(init.body))
            : undefined;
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
        case "GET /api/posts?tab=all":
        case "GET /api/posts?tab=following":
          return state.access ? json(200, emptyPage) : json(401, { error: "ログインしてください" });
        case "POST /api/posts": {
          if (!state.access) return json(401, { error: "ログインしてください" });
          const b = body as { body: string };
          return json(201, makePost({ author: YAMADA, body: b.body, mine: true, createdAt: new Date().toISOString() }));
        }
        default:
          return json(404, { error: "見つかりません" });
      }
    }),
  );
  return { calls, override, state };
}

/** 今の URL（パスとクエリ）を画面に出す。タブの切り替えで URL が変わるかを確かめる */
function CurrentUrl() {
  const location = useLocation();
  return <output data-testid="url">{location.pathname + location.search}</output>;
}

/** 新しい投稿があるかを確かめる間隔（60秒）だけ時間を進める（そのあいだの通信の返事も待つ） */
const waitCheckInterval = () => act(() => vi.advanceTimersByTimeAsync(NEW_POSTS_CHECK_INTERVAL_MS));

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
      <CurrentUrl />
    </MemoryRouter>,
  );
}

/** タイムライン（S3）が開いたか */
const findTimeline = () => screen.findByRole("heading", { name: "タイムライン" });

describe("S2 ログイン", () => {
  it("正しいメールアドレスとパスワードでログインすると、タイムラインへ移る", async () => {
    const server = fakeServer();
    const user = userEvent.setup();
    renderAt("/login");

    await user.type(screen.getByLabelText("メールアドレス"), "yamada@example.com");
    await user.type(screen.getByLabelText("パスワード"), "password123");
    await user.click(screen.getByRole("button", { name: "ログイン" }));

    expect(await findTimeline()).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent(/^\/$/);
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
    expect(screen.queryByRole("heading", { name: "タイムライン" })).not.toBeInTheDocument();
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
  it("登録すると、ログインした状態でタイムラインへ移る。表示名は前後の空白を除いて送る", async () => {
    const server = fakeServer();
    const user = userEvent.setup();
    renderAt("/signup");

    await fillSignup(user);
    await user.click(screen.getByRole("button", { name: "登録する" }));

    expect(await findTimeline()).toBeInTheDocument();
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
    expect(screen.queryByRole("heading", { name: "タイムライン" })).not.toBeInTheDocument();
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

    expect(await screen.findByText("まだ投稿がありません。最初の投稿をしてみましょう")).toBeInTheDocument();
    // A4（画面とヘッダー）・A5 のどれも 401 になり、再発行してからそれぞれを呼び直す
    const paths = server.calls.map((c) => `${c.method} ${c.path}`);
    expect(paths[0]).toBe("GET /api/me");
    expect(paths).toContain("POST /api/auth/refresh");
    expect(paths.filter((p) => p === "GET /api/me")).toHaveLength(4);
    expect(paths.filter((p) => p === "GET /api/posts?tab=all")).toHaveLength(2);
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

describe("S3 タイムライン", () => {
  it("「すべて」タブで投稿を新しい順に出す。件数はコメント数・いいね数だけで、本文は文字のまま出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const newer = makePost({ body: "<b>太字にならない</b>\n2行目", commentCount: 3, likeCount: 12, likedByMe: true });
    const older = makePost({
      author: YAMADA,
      body: "古い投稿",
      createdAt: "2026-12-11T01:00:00Z",
      editedAt: "2026-12-11T02:00:00Z",
    });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [newer, older], nextCursor: null });
    renderAt("/");

    const articles = await screen.findAllByRole("article");
    expect(articles).toHaveLength(2);
    const first = within(articles[0]);
    expect(first.getByText("佐藤 花子")).toBeInTheDocument();
    expect(articles[0]).toHaveTextContent("佐藤 花子 @sato ・ 5分前");
    expect(first.getByText("5分前")).toBeInTheDocument();
    expect(first.getByRole("link", { name: /太字にならない/ })).toHaveTextContent("<b>太字にならない</b>\n2行目", {
      normalizeWhitespace: false,
    });
    expect(articles[0].querySelector("b")).toBeNull();
    // 見た目は「💬 3」「♥ 12」、読み上げ用には文字で「コメント 3件」などを置く（aria-label には頼らない）
    expect(first.getByText("コメント 3件")).toBeInTheDocument();
    expect(first.getByText("いいね 12件（いいね済み）")).toBeInTheDocument();
    expect(articles[0]).toHaveTextContent("💬 3");
    expect(articles[0]).toHaveTextContent("♥ 12");
    expect(within(articles[1]).getByText("いいね 0件")).toBeInTheDocument();
    expect(articles[0].querySelector("[aria-label]")).toBeNull();
    // 編集した投稿は「（編集済み）」、1日以上前は日付で出す
    expect(within(articles[1]).getByText(/12月11日/)).toBeInTheDocument();
    expect(articles[1]).toHaveTextContent("（編集済み）");
    expect(articles[0]).not.toHaveTextContent("（編集済み）");
    // インプレッション数とリツイートはどこにも出さない（T20）
    expect(document.body).not.toHaveTextContent(/インプレッション|リツイート/);
  });

  it("投稿すると一番上に足し、フォームを空に戻す。本文は multipart/form-data で送る", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [makePost({ body: "前からある投稿" })], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    const input = await screen.findByLabelText("投稿の本文");
    await user.type(input, "今日はいい天気！");
    expect(screen.getByText("8/280")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "投稿" }));

    await waitFor(() => expect(screen.getAllByRole("article")).toHaveLength(2));
    expect(screen.getAllByRole("article")[0]).toHaveTextContent("今日はいい天気！");
    expect(input).toHaveValue("");
    expect(screen.getByText("0/280")).toBeInTheDocument();
    const create = server.calls.find((c) => c.method === "POST" && c.path === "/api/posts");
    expect(create).toMatchObject({ body: { body: "今日はいい天気！" } });
    expect(create?.xsrf).toBeTruthy();
  });

  it("T7 空・空白と改行だけ・281文字以上のときは「投稿」を押せない", async () => {
    fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/");

    const input = await screen.findByLabelText("投稿の本文");
    const button = screen.getByRole("button", { name: "投稿" });
    expect(button).toBeDisabled();

    await user.type(input, "  {Enter}  ");
    expect(button).toBeDisabled();

    await user.clear(input);
    await user.click(input);
    await user.paste("あ".repeat(280));
    expect(button).toBeEnabled();

    await user.type(input, "い");
    expect(screen.getByText("281/280")).toBeInTheDocument();
    expect(button).toBeDisabled();
  });

  it("絵文字は見た目の1文字として数える", async () => {
    fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/");

    await user.click(await screen.findByLabelText("投稿の本文"));
    await user.paste("👨‍👩‍👧👍");
    expect(screen.getByText("2/280")).toBeInTheDocument();
  });

  it("投稿に失敗したら、理由を出して入力は残す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["POST /api/posts"] = () => json(400, { error: "1〜280文字で入力してください" });
    const user = userEvent.setup();
    renderAt("/");

    const input = await screen.findByLabelText("投稿の本文");
    await user.type(input, "こんにちは");
    await user.click(screen.getByRole("button", { name: "投稿" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("1〜280文字で入力してください");
    expect(input).toHaveValue("こんにちは");
  });

  it("「フォロー中」タブに切り替えると URL が変わり、そのタブの投稿を読み込む", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/posts?tab=following"] = () =>
      json(200, { items: [makePost({ body: "フォローしている人の投稿" })], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    expect(await screen.findByText("まだ投稿がありません。最初の投稿をしてみましょう")).toBeInTheDocument();
    await user.click(screen.getByRole("tab", { name: "フォロー中" }));

    expect(await screen.findByText("フォローしている人の投稿")).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/?tab=following");
    expect(screen.getByRole("tab", { name: "フォロー中" })).toHaveAttribute("aria-selected", "true");
    expect(server.calls.some((c) => c.path === "/api/posts?tab=following")).toBe(true);
  });

  it("/?tab=following を開くと「フォロー中」タブが開き、投稿がなければユーザー検索へ案内する", async () => {
    fakeServer({ access: true, refresh: true });
    renderAt("/?tab=following");

    expect(await screen.findByText("まだ投稿がありません。ユーザーを検索してフォローしてみましょう")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "ユーザーを探す" })).toHaveAttribute("href", "/search");
    expect(screen.getByRole("tab", { name: "フォロー中" })).toHaveAttribute("aria-selected", "true");
  });

  it("投稿の本文を押すと、投稿詳細（S4）へ移る", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost({ body: "詳細を見る投稿" });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    server.override[`GET /api/posts/${post.id}`] = () => json(200, post);
    const user = userEvent.setup();
    renderAt("/");

    await user.click(await screen.findByRole("link", { name: "詳細を見る投稿" }));

    expect(await screen.findByRole("heading", { name: "投稿" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent(`/posts/${post.id}`);
  });

  it("「もっと見る」で続きを下に足し、続きがなくなったらボタンを消す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const page1 = Array.from({ length: 20 }, (_, i) => makePost({ body: `1ページ目 ${i + 1}` }));
    const page2 = [makePost({ body: "2ページ目 1" })];
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: page1, nextCursor: "CURSOR1" });
    server.override["GET /api/posts?tab=all&cursor=CURSOR1"] = () => json(200, { items: page2, nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    await user.click(await screen.findByRole("button", { name: "もっと見る" }));

    expect(await screen.findByText("2ページ目 1")).toBeInTheDocument();
    expect(screen.getAllByRole("article")).toHaveLength(21);
    expect(screen.getAllByRole("article")[20]).toHaveTextContent("2ページ目 1");
    expect(screen.queryByRole("button", { name: "もっと見る" })).not.toBeInTheDocument();
  });

  it("新しい投稿は自動では出さず、「最新を読み込む」を押すと今のタブの最初の20件を読み直す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const old = makePost({ body: "前からある投稿" });
    server.override["GET /api/posts?tab=following"] = () => json(200, { items: [old], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/?tab=following");

    expect(await screen.findByText("前からある投稿")).toBeInTheDocument();
    // ほかの人が投稿した（サーバーの返事が変わった）。押すまでは一覧は変わらない
    const fresh = makePost({ body: "ほかの人の新しい投稿" });
    server.override["GET /api/posts?tab=following"] = () => json(200, { items: [fresh, old], nextCursor: null });
    expect(screen.queryByText("ほかの人の新しい投稿")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "最新を読み込む" }));

    await waitFor(() => expect(screen.getAllByRole("article")).toHaveLength(2));
    expect(screen.getAllByRole("article")[0]).toHaveTextContent("ほかの人の新しい投稿");
    expect(screen.getAllByRole("article")[1]).toHaveTextContent("前からある投稿");
    const loads = server.calls.filter((c) => c.path === "/api/posts?tab=following");
    expect(loads).toHaveLength(2);
    expect(screen.getByRole("button", { name: "最新を読み込む" })).toBeEnabled();
  });

  it("「最新を読み込む」に失敗したら、エラーを出して今の一覧は残す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [makePost({ body: "表示中の投稿" })], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    expect(await screen.findByText("表示中の投稿")).toBeInTheDocument();
    server.override["GET /api/posts?tab=all"] = () => Promise.reject(new TypeError("Failed to fetch"));
    await user.click(screen.getByRole("button", { name: "最新を読み込む" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("通信に失敗しました");
    expect(screen.getByText("表示中の投稿")).toBeInTheDocument();
  });

  it("いいねしたあとに「最新を読み込む」で読み直したら、サーバーの新しいいいね数を出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost({ body: "いいねする投稿", likeCount: 0, likedByMe: false });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    server.override[`PUT /api/posts/${post.id}/like`] = () => json(200, { likeCount: 1, likedByMe: true });
    const user = userEvent.setup();
    renderAt("/");

    const article = (await screen.findAllByRole("article"))[0];
    await user.click(within(article).getByRole("button", { name: "いいね" }));
    expect(await within(article).findByRole("button", { name: "いいねを取り消す" })).toHaveTextContent("♥ 1");

    // ほかの人もいいねした。読み直すと 2件と出る（押したときの 1件のままにしない）
    server.override["GET /api/posts?tab=all"] = () =>
      json(200, { items: [{ ...post, likeCount: 2, likedByMe: true }], nextCursor: null });
    await user.click(screen.getByRole("button", { name: "最新を読み込む" }));
    await waitFor(() =>
      expect(within(screen.getAllByRole("article")[0]).getByRole("button", { name: "いいねを取り消す" })).toHaveTextContent("♥ 2"),
    );
  });

  it("いいねしたあとに別の画面で取り消してから「最新を読み込む」で読み直したら、取り消したあとの数を出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost({ body: "いいねする投稿", likeCount: 0, likedByMe: false });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    server.override[`PUT /api/posts/${post.id}/like`] = () => json(200, { likeCount: 1, likedByMe: true });
    const user = userEvent.setup();
    renderAt("/");

    const article = (await screen.findAllByRole("article"))[0];
    await user.click(within(article).getByRole("button", { name: "いいね" }));
    expect(await within(article).findByRole("button", { name: "いいねを取り消す" })).toHaveTextContent("♥ 1");

    // 別の画面で取り消したので、サーバーは最初に読み込んだときと同じ値（0件・いいねなし）を返す
    await user.click(screen.getByRole("button", { name: "最新を読み込む" }));
    await waitFor(() =>
      expect(within(screen.getAllByRole("article")[0]).getByRole("button", { name: "いいね" })).toHaveTextContent("♡ 0"),
    );
  });

  describe("新着の通知", () => {
    afterEach(() => {
      vi.useRealTimers();
      vi.restoreAllMocks();
    });

    it("60秒ごとに確かめ、新しい投稿があれば一覧は変えずに知らせる。押すと一番上までスクロールして読み直す", async () => {
      vi.useFakeTimers({ shouldAdvanceTime: true });
      const scrollTo = vi.spyOn(window, "scrollTo").mockImplementation(() => undefined);
      const server = fakeServer({ access: true, refresh: true });
      const old = makePost({ body: "前からある投稿" });
      server.override["GET /api/posts?tab=all"] = () => json(200, { items: [old], nextCursor: null });
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
      renderAt("/");
      expect(await screen.findByText("前からある投稿")).toBeInTheDocument();

      // 新しい投稿がまだないうちは、60秒たっても何も出さない
      await waitCheckInterval();
      expect(server.calls.filter((c) => c.path === "/api/posts?tab=all")).toHaveLength(2);
      expect(screen.queryByRole("button", { name: /新しい投稿があります/ })).not.toBeInTheDocument();

      // ほかの人が投稿した。次に確かめたときに知らせるが、一覧には足さない
      const fresh = makePost({ body: "ほかの人の新しい投稿" });
      server.override["GET /api/posts?tab=all"] = () => json(200, { items: [fresh, old], nextCursor: null });
      await waitCheckInterval();
      const banner = await screen.findByRole("button", { name: /新しい投稿があります/ });
      // 読み上げでも出たことが伝わるよう、<output>（role="status"）の中に出す
      expect(banner.closest("output")).not.toBeNull();
      expect(screen.queryByText("ほかの人の新しい投稿")).not.toBeInTheDocument();

      await user.click(banner);

      expect(await screen.findByText("ほかの人の新しい投稿")).toBeInTheDocument();
      expect(screen.getAllByRole("article")[0]).toHaveTextContent("ほかの人の新しい投稿");
      expect(scrollTo).toHaveBeenCalledWith({ top: 0, behavior: "smooth" });
      expect(screen.queryByRole("button", { name: /新しい投稿があります/ })).not.toBeInTheDocument();
    });

    it("自分の投稿は知らせない。タブを切り替えたら通知は消える", async () => {
      vi.useFakeTimers({ shouldAdvanceTime: true });
      const server = fakeServer({ access: true, refresh: true });
      let items: Post[] = [];
      server.override["GET /api/posts?tab=all"] = () => json(200, { items, nextCursor: null });
      server.override["POST /api/posts"] = (body) => {
        const post = makePost({ author: YAMADA, body: (body as { body: string }).body, mine: true });
        items = [post, ...items];
        return json(201, post);
      };
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
      renderAt("/");

      await user.type(await screen.findByLabelText("投稿の本文"), "自分の投稿");
      await user.click(screen.getByRole("button", { name: "投稿" }));
      expect(await screen.findByText("自分の投稿")).toBeInTheDocument();
      await waitCheckInterval();
      expect(screen.queryByRole("button", { name: /新しい投稿があります/ })).not.toBeInTheDocument();

      // ほかの人が投稿したので知らせる。「フォロー中」に切り替えると消える
      items = [makePost({ body: "ほかの人の投稿" }), ...items];
      await waitCheckInterval();
      expect(await screen.findByRole("button", { name: /新しい投稿があります/ })).toBeInTheDocument();
      await user.click(screen.getByRole("tab", { name: "フォロー中" }));
      expect(await screen.findByText("まだ投稿がありません。ユーザーを検索してフォローしてみましょう")).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /新しい投稿があります/ })).not.toBeInTheDocument();
    });
  });
});

let nextCommentId = 5000;

/** テスト用のコメント */
function makeComment(postId: number, overrides: Partial<Comment> = {}): Comment {
  return {
    id: nextCommentId++,
    postId,
    author: { username: "sato", displayName: "佐藤 花子", avatarUrl: null },
    body: "いいですね！",
    mine: false,
    createdAt: new Date(Date.now() - 3 * 60 * 1000).toISOString(),
    ...overrides,
  };
}

/** 投稿詳細を開く。サーバーは post を返し、編集（PATCH）は送った本文で書き換えて返す */
async function openDetail(post: Post, comments: Page<Comment> = { items: [], nextCursor: null }) {
  const server = fakeServer({ access: true, refresh: true });
  server.override[`GET /api/posts/${post.id}`] = () => json(200, post);
  server.override[`GET /api/posts/${post.id}/comments`] = () => json(200, comments);
  server.override[`PATCH /api/posts/${post.id}`] = (body) =>
    json(200, { ...post, body: (body as { body: string }).body, editedAt: new Date().toISOString() });
  server.override[`DELETE /api/posts/${post.id}`] = () => noContent();
  const user = userEvent.setup();
  renderAt(`/posts/${post.id}`);
  const article = await screen.findByRole("article");
  return { server, user, article };
}

describe("S4 投稿詳細", () => {
  it("投稿と正確な日時を出す。他人の投稿には「編集」「削除」を出さない（T13・T23）", async () => {
    const { article } = await openDetail(makePost({ body: "他人の投稿", createdAt: "2026-12-11T01:00:00Z" }));

    expect(article).toHaveTextContent("他人の投稿");
    expect(within(article).getByText("2026/12/11 10:00")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "編集" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "削除" })).not.toBeInTheDocument();
    expect(document.body).not.toHaveTextContent(/インプレッション|リツイート/);
  });

  it("T22 自分の投稿を編集すると、新しい本文と「（編集済み）」を出す", async () => {
    const post = makePost({ author: YAMADA, mine: true, body: "前の本文" });
    const { server, user, article } = await openDetail(post);

    await user.click(within(article).getByRole("button", { name: "編集" }));
    const dialog = await screen.findByRole("dialog", { name: "投稿を編集" });
    const input = within(dialog).getByLabelText("投稿の本文");
    expect(input).toHaveValue("前の本文");
    expect(within(dialog).getByText("4/280")).toBeInTheDocument();
    expect(within(dialog).getByText("編集できるのは本文だけです。画像は変えられません")).toBeInTheDocument();

    await user.clear(input);
    await user.type(input, "新しい本文");
    await user.click(within(dialog).getByRole("button", { name: "保存" }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(screen.getByRole("article")).toHaveTextContent("新しい本文");
    expect(screen.getByRole("article")).toHaveTextContent("（編集済み）");
    const patch = server.calls.find((c) => c.method === "PATCH");
    expect(patch).toMatchObject({ path: `/api/posts/${post.id}`, body: { body: "新しい本文" } });
    expect(patch?.xsrf).toBeTruthy();
  });

  it("本文を変えずに「保存」したら、何も送らずに閉じる", async () => {
    const { server, user, article } = await openDetail(makePost({ author: YAMADA, mine: true }));

    await user.click(within(article).getByRole("button", { name: "編集" }));
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "保存" }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(server.calls.some((c) => c.method === "PATCH")).toBe(false);
    expect(screen.getByRole("article")).not.toHaveTextContent("（編集済み）");
  });

  it("「キャンセル」と Esc では変更を捨てて閉じる。空や281文字では保存できない", async () => {
    const { server, user, article } = await openDetail(makePost({ author: YAMADA, mine: true, body: "元の本文" }));

    await user.click(within(article).getByRole("button", { name: "編集" }));
    let dialog = await screen.findByRole("dialog");
    const input = within(dialog).getByLabelText("投稿の本文");
    await user.clear(input);
    expect(within(dialog).getByRole("button", { name: "保存" })).toBeDisabled();
    await user.type(input, "あ".repeat(281));
    expect(within(dialog).getByRole("button", { name: "保存" })).toBeDisabled();
    await user.click(within(dialog).getByRole("button", { name: "キャンセル" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());

    // 開き直すと元の本文に戻っている。Esc でも閉じる
    await user.click(within(article).getByRole("button", { name: "編集" }));
    dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByLabelText("投稿の本文")).toHaveValue("元の本文");
    await user.type(within(dialog).getByLabelText("投稿の本文"), "追加");
    await user.keyboard("{Escape}");
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());

    expect(screen.getByRole("article")).toHaveTextContent("元の本文");
    expect(server.calls.some((c) => c.method === "PATCH")).toBe(false);
  });

  it("T12 削除はアプリの確認画面で確かめてから行い、キャンセル・Esc なら消さない。「削除」ならタイムラインへ戻る", async () => {
    const post = makePost({ author: YAMADA, mine: true });
    const { server, user, article } = await openDetail(post);
    // ブラウザ標準の確認（window.confirm）は使わない
    const confirm = vi.spyOn(window, "confirm");

    await user.click(within(article).getByRole("button", { name: "削除" }));
    let dialog = await screen.findByRole("dialog", { name: "この投稿を削除しますか？" });
    // 開いたときは「キャンセル」を選んだ状態（Enter を続けて押しても消えない）
    await waitFor(() => expect(within(dialog).getByRole("button", { name: "キャンセル" })).toHaveFocus());
    await user.click(within(dialog).getByRole("button", { name: "キャンセル" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());

    await user.click(within(article).getByRole("button", { name: "削除" }));
    await screen.findByRole("dialog");
    await user.keyboard("{Escape}");
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(server.calls.some((c) => c.method === "DELETE")).toBe(false);

    await user.click(within(article).getByRole("button", { name: "削除" }));
    dialog = await screen.findByRole("dialog");
    await user.click(within(dialog).getByRole("button", { name: "削除" }));
    expect(await findTimeline()).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent(/^\/$/);
    expect(server.calls.find((c) => c.method === "DELETE")).toMatchObject({ path: `/api/posts/${post.id}` });
    expect(confirm).not.toHaveBeenCalled();
    confirm.mockRestore();
  });

  it("削除された投稿の URL を開くと「この投稿は削除されました」と出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/posts/5"] = () => json(404, { error: "この投稿は削除されました" });
    renderAt("/posts/5");

    expect(await screen.findByRole("alert")).toHaveTextContent("この投稿は削除されました");
    expect(screen.queryByRole("article")).not.toBeInTheDocument();
  });

  it("「← 戻る」で、URL を直接開いたときはタイムラインへ戻る", async () => {
    const { user } = await openDetail(makePost());

    await user.click(screen.getByRole("button", { name: "← 戻る" }));
    expect(await findTimeline()).toBeInTheDocument();
  });
});

describe("いいね（F6）", () => {
  it("T10 ♡ を押すとすぐ ♥ と数+1 に変わり、もう一度押すと取り消す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost({ likeCount: 2 });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    server.override[`PUT /api/posts/${post.id}/like`] = () => json(200, { likeCount: 3, likedByMe: true });
    server.override[`DELETE /api/posts/${post.id}/like`] = () => json(200, { likeCount: 2, likedByMe: false });
    const user = userEvent.setup();
    renderAt("/");

    const article = await screen.findByRole("article");
    await user.click(within(article).getByRole("button", { name: "いいね" }));

    const unlike = await within(article).findByRole("button", { name: "いいねを取り消す" });
    expect(unlike).toHaveTextContent("♥ 3");
    expect(within(article).getByText("いいね 3件（いいね済み）")).toBeInTheDocument();
    expect(server.calls.find((c) => c.method === "PUT")?.xsrf).toBeTruthy();

    await user.click(unlike);
    expect(await within(article).findByRole("button", { name: "いいね" })).toHaveTextContent("♡ 2");
    expect(server.calls.filter((c) => c.path === `/api/posts/${post.id}/like`).map((c) => c.method)).toEqual([
      "PUT",
      "DELETE",
    ]);
  });

  it("サーバーの返事を待たずに表示を変え、失敗したら元に戻して「通信に失敗しました」と出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost({ likeCount: 5 });
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    // 返事を待たせて、押した直後の表示を確かめる。そのあと通信の失敗にする
    const pending: { fail?: () => void } = {};
    server.override[`PUT /api/posts/${post.id}/like`] = () =>
      new Promise((_, reject) => {
        pending.fail = () => reject(new TypeError("Failed to fetch"));
      });
    const user = userEvent.setup();
    renderAt("/");

    const article = await screen.findByRole("article");
    await user.click(within(article).getByRole("button", { name: "いいね" }));
    expect(within(article).getByRole("button", { name: "いいねを取り消す" })).toHaveTextContent("♥ 6");

    pending.fail?.();
    expect(await screen.findByText("通信に失敗しました")).toBeInTheDocument();
    expect(within(article).getByRole("button", { name: "いいね" })).toHaveTextContent("♡ 5");
  });

  it("投稿詳細（S4）でも押せる", async () => {
    const post = makePost({ likeCount: 0 });
    const { server, user, article } = await openDetail(post);
    server.override[`PUT /api/posts/${post.id}/like`] = () => json(200, { likeCount: 1, likedByMe: true });

    await user.click(within(article).getByRole("button", { name: "いいね" }));
    expect(await within(article).findByRole("button", { name: "いいねを取り消す" })).toHaveTextContent("♥ 1");
  });
});

describe("コメント（F5）", () => {
  it("コメントを古い順に出し、自分のコメントにだけ「削除」を出す。本文は文字のまま出す", async () => {
    const post = makePost({ author: YAMADA, mine: true, commentCount: 2 });
    const older = makeComment(post.id, { body: "<b>古い</b>", createdAt: "2026-12-11T01:00:00Z" });
    const mine = makeComment(post.id, { author: YAMADA, body: "自分のコメント", mine: true });
    await openDetail(post, { items: [older, mine], nextCursor: null });

    const list = await screen.findByRole("list", { name: "コメント" });
    const items = within(list).getAllByRole("listitem");
    expect(items).toHaveLength(2);
    // 年が変わると「2026年12月11日」になる（年の出し方は format.test.ts で確かめる）
    expect(items[0]).toHaveTextContent(/佐藤 花子 @sato ・ (2026年)?12月11日/);
    expect(items[0]).toHaveTextContent("<b>古い</b>");
    expect(items[0].querySelector("b")).toBeNull();
    // 自分の投稿についた他人のコメントにも「削除」は出さない（T13）
    expect(within(items[0]).queryByRole("button", { name: "削除" })).not.toBeInTheDocument();
    expect(within(items[1]).getByRole("button", { name: "削除" })).toBeInTheDocument();
  });

  it("T11 コメントすると一覧の一番下に足し、コメント数を1増やす。入力欄は空に戻す", async () => {
    const post = makePost({ commentCount: 1 });
    const { server, user, article } = await openDetail(post, { items: [makeComment(post.id)], nextCursor: null });
    server.override[`POST /api/posts/${post.id}/comments`] = (body) =>
      json(201, makeComment(post.id, { author: YAMADA, mine: true, body: (body as { body: string }).body }));

    const input = await screen.findByLabelText("コメントの本文");
    const send = screen.getByRole("button", { name: "送信" });
    expect(send).toBeDisabled();
    await user.type(input, "  ");
    expect(send).toBeDisabled();
    await user.type(input, "私もそう思います");
    expect(screen.getByText("10/280")).toBeInTheDocument();
    await user.click(send);

    const items = await within(screen.getByRole("list", { name: "コメント" })).findAllByRole("listitem");
    expect(items).toHaveLength(2);
    expect(items[1]).toHaveTextContent("私もそう思います");
    expect(input).toHaveValue("");
    expect(within(article).getByText("コメント 2件")).toBeInTheDocument();
    expect(server.calls.find((c) => c.method === "POST" && c.path.endsWith("/comments"))?.body).toEqual({
      body: "  私もそう思います",
    });
  });

  it("自分のコメントは確かめてから削除し、コメント数を1減らす。キャンセルなら消さない", async () => {
    const post = makePost({ commentCount: 1 });
    const mine = makeComment(post.id, { author: YAMADA, mine: true, body: "消すコメント" });
    const { server, user, article } = await openDetail(post, { items: [mine], nextCursor: null });
    server.override[`DELETE /api/comments/${mine.id}`] = () => noContent();
    const list = await screen.findByRole("list", { name: "コメント" });

    await user.click(within(list).getByRole("button", { name: "削除" }));
    let dialog = await screen.findByRole("dialog", { name: "このコメントを削除しますか？" });
    await user.click(within(dialog).getByRole("button", { name: "キャンセル" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(server.calls.some((c) => c.method === "DELETE")).toBe(false);

    await user.click(within(list).getByRole("button", { name: "削除" }));
    dialog = await screen.findByRole("dialog");
    await user.click(within(dialog).getByRole("button", { name: "削除" }));
    await waitFor(() => expect(within(list).queryAllByRole("listitem")).toHaveLength(0));
    expect(within(article).getByText("コメント 0件")).toBeInTheDocument();
  });

  it("「もっと見る」で続きを下に足す。先にコメントしたものが続きに入っていても2回は出さない", async () => {
    const post = makePost({ commentCount: 21 });
    const page1 = Array.from({ length: 20 }, (_, i) => makeComment(post.id, { body: `コメント ${i + 1}` }));
    const mineNew = makeComment(post.id, { author: YAMADA, mine: true, body: "今書いたコメント" });
    const { server, user } = await openDetail(post, { items: page1, nextCursor: "C1" });
    server.override[`POST /api/posts/${post.id}/comments`] = () => json(201, mineNew);
    server.override[`GET /api/posts/${post.id}/comments?cursor=C1`] = () =>
      json(200, { items: [makeComment(post.id, { body: "コメント 21" }), mineNew], nextCursor: null });

    await user.type(await screen.findByLabelText("コメントの本文"), "今書いたコメント");
    await user.click(screen.getByRole("button", { name: "送信" }));
    await screen.findByText("今書いたコメント");
    await user.click(screen.getByRole("button", { name: "もっと見る" }));

    await screen.findByText("コメント 21");
    expect(screen.getAllByText("今書いたコメント")).toHaveLength(1);
    expect(within(screen.getByRole("list", { name: "コメント" })).getAllByRole("listitem")).toHaveLength(22);
    expect(screen.queryByRole("button", { name: "もっと見る" })).not.toBeInTheDocument();
  });
});

/** テスト用のプロフィール（佐藤 花子） */
function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    username: "sato",
    displayName: "佐藤 花子",
    avatarUrl: null,
    bio: "よろしくお願いします",
    followedByMe: false,
    me: false,
    followingCount: 12,
    followerCount: 34,
    ...overrides,
  };
}

/** S5 を開く。サーバーは profile と posts を返す */
async function openProfile(profile: UserProfile, posts: Post[] = []) {
  const server = fakeServer({ access: true, refresh: true });
  server.override[`GET /api/users/${profile.username}`] = () => json(200, profile);
  server.override[`GET /api/users/${profile.username}/posts`] = () => json(200, { items: posts, nextCursor: null });
  const user = userEvent.setup();
  renderAt(`/users/${profile.username}`);
  await screen.findByRole("heading", { name: profile.displayName });
  return { server, user };
}

describe("S5 プロフィール", () => {
  it("アイコン・表示名・ユーザー名・自己紹介・件数と、その人の投稿を出す", async () => {
    await openProfile(makeProfile(), [makePost({ body: "佐藤の投稿" })]);

    const main = screen.getByRole("main");
    expect(main).toHaveTextContent("@sato");
    expect(main).toHaveTextContent("よろしくお願いします");
    expect(screen.getByRole("link", { name: "12 フォロー中" })).toHaveAttribute("href", "/users/sato/following");
    expect(screen.getByRole("link", { name: "34 フォロワー" })).toHaveAttribute("href", "/users/sato/followers");
    expect(screen.getByRole("article")).toHaveTextContent("佐藤の投稿");
    expect(screen.queryByRole("button", { name: "編集" })).not.toBeInTheDocument();
  });

  it("T15 「フォロー」を押すとすぐ「フォロー中」に変わり、フォロワー数が1増える。マウスを乗せると「フォロー解除」", async () => {
    const { server, user } = await openProfile(makeProfile());
    server.override["PUT /api/users/sato/follow"] = () => json(200, { followedByMe: true, followerCount: 35 });
    server.override["DELETE /api/users/sato/follow"] = () => json(200, { followedByMe: false, followerCount: 34 });

    await user.click(screen.getByRole("button", { name: "フォロー" }));
    const following = await screen.findByRole("button", { name: "フォロー中" });
    expect(screen.getByRole("link", { name: "35 フォロワー" })).toBeInTheDocument();
    expect(server.calls.find((c) => c.method === "PUT")?.xsrf).toBeTruthy();

    // マウスを一度離して乗せ直すと「フォロー解除」。押すと解除し、確認は出さない（T16）
    await user.unhover(following);
    await user.hover(following);
    expect(following).toHaveTextContent("フォロー解除");
    await user.click(following);
    expect(await screen.findByRole("button", { name: "フォロー" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "34 フォロワー" })).toBeInTheDocument();
  });

  it("キーボードで「フォロー中」を選んだときも「フォロー解除」と出し、Enter で解除できる", async () => {
    const { server, user } = await openProfile(makeProfile({ followedByMe: true, followerCount: 35 }));
    server.override["DELETE /api/users/sato/follow"] = () => json(200, { followedByMe: false, followerCount: 34 });
    const following = screen.getByRole("button", { name: "フォロー中" });

    // Tab で「フォロー中」まで進む
    for (let i = 0; i < 20 && document.activeElement !== following; i++) await user.tab();
    expect(following).toHaveFocus();
    expect(following).toHaveTextContent("フォロー解除");

    await user.keyboard("{Enter}");
    expect(await screen.findByRole("button", { name: "フォロー" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "34 フォロワー" })).toBeInTheDocument();
  });

  it("フォローに失敗したら、ボタンと件数を元に戻して「通信に失敗しました」と出す", async () => {
    const { server, user } = await openProfile(makeProfile());
    server.override["PUT /api/users/sato/follow"] = () => json(500, { error: "サーバーでエラーが起きました" });

    await user.click(screen.getByRole("button", { name: "フォロー" }));

    expect(await screen.findByText("通信に失敗しました")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "フォロー" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "34 フォロワー" })).toBeInTheDocument();
  });

  it("T17 自分のプロフィールには「フォロー」を出さず、「編集」を出す", async () => {
    await openProfile(makeProfile({ username: "yamada", displayName: "山田 太郎", me: true }));

    expect(screen.getByRole("link", { name: "編集" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /フォロー/ })).not.toBeInTheDocument();
  });

  it("存在しないユーザーを開くと「このユーザーは見つかりませんでした」と出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/users/nobody"] = () => json(404, { error: "このユーザーは見つかりませんでした" });
    server.override["GET /api/users/nobody/posts"] = () => json(404, { error: "このユーザーは見つかりませんでした" });
    renderAt("/users/nobody");

    expect(await screen.findByRole("alert")).toHaveTextContent("このユーザーは見つかりませんでした");
  });

  it("T24 タイムラインの投稿者の名前・コメントした人の名前から、その人のプロフィールへ移る", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const post = makePost();
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [post], nextCursor: null });
    server.override["GET /api/users/sato"] = () => json(200, makeProfile());
    server.override["GET /api/users/sato/posts"] = () => json(200, { items: [], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    await user.click(within(await screen.findByRole("article")).getByRole("link", { name: "佐藤 花子 @sato" }));
    expect(await screen.findByRole("heading", { name: "佐藤 花子" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "フォロー" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/users/sato");
  });

  it("コメントした人の名前を押すと、その人のプロフィールへ移る", async () => {
    const post = makePost();
    await openDetail(post, { items: [makeComment(post.id)], nextCursor: null });

    const list = await screen.findByRole("list", { name: "コメント" });
    expect(within(list).getByRole("link", { name: "佐藤 花子 @sato" })).toHaveAttribute("href", "/users/sato");
  });

  it("ヘッダーの自分のアイコンで、自分のプロフィールへ移る", async () => {
    fakeServer({ access: true, refresh: true });
    renderAt("/");

    expect(await screen.findByRole("link", { name: "自分のプロフィール" })).toHaveAttribute("href", "/users/yamada");
  });
});

/** S6 を直接開く（今の値は GET /api/me の YAMADA） */
async function openEdit() {
  const server = fakeServer({ access: true, refresh: true });
  const user = userEvent.setup();
  renderAt("/settings/profile");
  await screen.findByRole("heading", { name: "プロフィールを編集" });
  return { server, user };
}

/** S6 に出ているアイコンの画像の src（未設定で頭文字のときは null） */
const avatarSrc = () => screen.getByRole("main").querySelector("img")?.getAttribute("src") ?? null;

describe("S6 プロフィール編集", () => {
  it("T18 自分のプロフィールの「編集」から開き、表示名・自己紹介を変えて保存すると、プロフィールに戻って新しい値が出る", async () => {
    const { server, user } = await openProfile(makeProfile({ username: "yamada", displayName: "山田 太郎", bio: null, me: true }));
    await user.click(screen.getByRole("link", { name: "編集" }));

    // 今の値が入っている
    const name = await screen.findByRole("textbox", { name: "表示名" });
    expect(name).toHaveValue("山田 太郎");
    const bio = screen.getByRole("textbox", { name: "自己紹介" });
    expect(bio).toHaveValue("");
    expect(screen.getByTestId("url")).toHaveTextContent("/settings/profile");

    server.override["PATCH /api/me/profile"] = (body) => {
      const b = body as { displayName: string; bio: string };
      server.override["GET /api/users/yamada"] = () =>
        json(200, makeProfile({ username: "yamada", displayName: b.displayName, bio: b.bio, me: true }));
      return json(200, { ...YAMADA, displayName: b.displayName, bio: b.bio });
    };
    await user.clear(name);
    await user.type(name, "  山田 花子 ");
    await user.type(bio, "1行目{Enter}2行目");
    expect(screen.getByText("7/160")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "保存" }));

    expect(await screen.findByRole("heading", { name: "山田 花子" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/users/yamada");
    expect(screen.getByRole("main")).toHaveTextContent("1行目 2行目");
    const patch = server.calls.find((c) => c.method === "PATCH");
    // 表示名は前後の空白を除いて送る。CSRF のトークンも付ける
    expect(patch?.body).toEqual({ displayName: "山田 花子", bio: "1行目\n2行目" });
    expect(patch?.xsrf).toBeTruthy();
  });

  it("表示名が空、自己紹介が160文字を超えるときは、欄の下にエラーを出して送らない", async () => {
    const { server, user } = await openEdit();
    const name = screen.getByRole("textbox", { name: "表示名" });
    await user.clear(name);
    await user.click(screen.getByRole("textbox", { name: "自己紹介" }));
    await user.paste("あ".repeat(161));
    expect(screen.getByText("161/160")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "保存" }));

    expect(screen.getByText("1〜50文字で入力してください")).toBeInTheDocument();
    expect(screen.getByText("160文字までで入力してください")).toBeInTheDocument();
    expect(server.calls.some((c) => c.method === "PATCH")).toBe(false);

    // 直すとエラーが消える
    await user.type(name, "山田");
    expect(screen.queryByText("1〜50文字で入力してください")).not.toBeInTheDocument();
  });

  it("サーバーが欄ごとのエラーを返したら、その欄の下に出して画面に残る", async () => {
    const { server, user } = await openEdit();
    server.override["PATCH /api/me/profile"] = () =>
      json(400, { error: "入力に誤りがあります", fields: { displayName: "1〜50文字で入力してください" } });

    await user.click(screen.getByRole("button", { name: "保存" }));

    expect(await screen.findByText("1〜50文字で入力してください")).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/settings/profile");
    expect(screen.getByRole("button", { name: "保存" })).toBeEnabled();
  });

  describe("アイコンの変更", () => {
    beforeEach(() => {
      URL.createObjectURL = vi.fn<(file: Blob) => string>(() => "blob:avatar-preview");
      URL.revokeObjectURL = vi.fn<(url: string) => void>();
    });

    it("「画像を変更」で選ぶとプレビューが出て、「保存」でアイコン（A18）を送ってから表示名・自己紹介（A17）を送り、プロフィールに戻る", async () => {
      const { server, user } = await openEdit();
      server.override["PUT /api/me/avatar"] = () => json(200, { ...YAMADA, avatarUrl: "https://images.example.test/avatar.png" });
      server.override["PATCH /api/me/profile"] = () => json(200, { ...YAMADA, avatarUrl: "https://images.example.test/avatar.png" });
      expect(avatarSrc()).toBeNull();

      expect(screen.getByRole("button", { name: "画像を変更" })).toBeInTheDocument();
      await user.upload(screen.getByLabelText("アイコンの画像を選ぶ"), png("me.png"));
      expect(avatarSrc()).toBe("blob:avatar-preview");

      await user.click(screen.getByRole("button", { name: "保存" }));

      await waitFor(() => expect(screen.getByTestId("url")).toHaveTextContent("/users/yamada"));
      const sent = server.calls.filter((c) => c.method === "PUT" || c.method === "PATCH");
      expect(sent.map((c) => `${c.method} ${c.path}`)).toEqual(["PUT /api/me/avatar", "PATCH /api/me/profile"]);
      expect((sent[0].body as { image: File }).image.name).toBe("me.png");
      expect(sent[0].xsrf).toBeTruthy();
      // 画面を離れたら、プレビュー用の URL を手放す
      expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:avatar-preview");
    });

    it("決めた形式以外や5MBを超える画像は、理由を出して付けず、保存してもアイコンは送らない", async () => {
      const { server, user } = await openEdit();
      server.override["PATCH /api/me/profile"] = () => json(200, YAMADA);
      const upload = userEvent.setup({ applyAccept: false });

      await upload.upload(screen.getByLabelText("アイコンの画像を選ぶ"), new File(["text"], "memo.txt", { type: "text/plain" }));
      expect(screen.getByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
      await upload.upload(screen.getByLabelText("アイコンの画像を選ぶ"), png("big.png", 5 * 1024 * 1024 + 1));
      expect(screen.getByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
      expect(avatarSrc()).toBeNull();

      await user.click(screen.getByRole("button", { name: "保存" }));
      await waitFor(() => expect(screen.getByTestId("url")).toHaveTextContent("/users/yamada"));
      expect(server.calls.some((c) => c.path === "/api/me/avatar")).toBe(false);
    });

    it("サーバーが画像を断ったら理由を出し、表示名・自己紹介も送らずに画面に残る", async () => {
      const { server, user } = await openEdit();
      server.override["PUT /api/me/avatar"] = () => json(400, { error: "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください" });

      await user.upload(screen.getByLabelText("アイコンの画像を選ぶ"), png("fake.png"));
      await user.click(screen.getByRole("button", { name: "保存" }));

      expect(await screen.findByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
      expect(screen.getByTestId("url")).toHaveTextContent("/settings/profile");
      expect(server.calls.some((c) => c.method === "PATCH")).toBe(false);
      expect(avatarSrc()).toBe("blob:avatar-preview");
      expect(screen.getByRole("button", { name: "保存" })).toBeEnabled();
    });

    it("アイコンは保存できて表示名・自己紹介の保存が失敗したら、画面に残り、「保存」を押し直してもアイコンはもう一度送らない", async () => {
      const { server, user } = await openEdit();
      server.override["PUT /api/me/avatar"] = () => json(200, { ...YAMADA, avatarUrl: "https://images.example.test/avatar.png" });
      let tries = 0;
      server.override["PATCH /api/me/profile"] = () => {
        tries++;
        return tries === 1 ? json(500, { error: "サーバーでエラーが起きました" }) : json(200, YAMADA);
      };

      await user.upload(screen.getByLabelText("アイコンの画像を選ぶ"), png("me.png"));
      await user.click(screen.getByRole("button", { name: "保存" }));

      expect(await screen.findByRole("alert")).toHaveTextContent("サーバーでエラーが起きました");
      expect(screen.getByTestId("url")).toHaveTextContent("/settings/profile");
      // 保存できたアイコンを出し、プレビュー用の URL は手放す
      expect(avatarSrc()).toBe("https://images.example.test/avatar.png");
      expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:avatar-preview");

      await user.click(screen.getByRole("button", { name: "保存" }));
      await waitFor(() => expect(screen.getByTestId("url")).toHaveTextContent("/users/yamada"));
      const sent = server.calls.filter((c) => c.method === "PUT" || c.method === "PATCH");
      expect(sent.map((c) => `${c.method} ${c.path}`)).toEqual(["PUT /api/me/avatar", "PATCH /api/me/profile", "PATCH /api/me/profile"]);
    });
  });

  it("ログインしていなければ、ログイン画面へ移る", async () => {
    fakeServer();
    renderAt("/settings/profile");
    expect(await screen.findByRole("button", { name: "ログイン" })).toBeInTheDocument();
  });
});

/** テスト用の一覧のユーザー */
function summary(overrides: Partial<UserSummary>): UserSummary {
  return { username: "x", displayName: "X", avatarUrl: null, bio: null, followedByMe: false, me: false, ...overrides };
}

describe("S7 フォロー・フォロワー一覧", () => {
  it("タブで切り替わり、各行にフォローボタンを出す。自分の行には出さない", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["GET /api/users/sato"] = () => json(200, makeProfile());
    server.override["GET /api/users/sato/following"] = () =>
      json(200, {
        items: [
          summary({ username: "suzuki", displayName: "鈴木 一郎", bio: "1行目\n2行目", followedByMe: true }),
          summary({ username: "yamada", displayName: "山田 太郎", me: true }),
        ],
        nextCursor: null,
      });
    server.override["GET /api/users/sato/followers"] = () =>
      json(200, { items: [summary({ username: "tanaka", displayName: "田中" })], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/users/sato/following");

    const list = await screen.findByRole("list", { name: "フォロー中" });
    const rows = within(list).getAllByRole("listitem");
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("佐藤 花子 @sato");
    expect(rows[0]).toHaveTextContent("1行目");
    expect(rows[0]).not.toHaveTextContent("2行目");
    expect(within(rows[0]).getByRole("button", { name: "フォロー中" })).toBeInTheDocument();
    expect(within(rows[1]).queryByRole("button")).not.toBeInTheDocument();
    expect(within(rows[0]).getByRole("link", { name: "鈴木 一郎 @suzuki" })).toHaveAttribute("href", "/users/suzuki");

    await user.click(screen.getByRole("tab", { name: "フォロワー" }));
    const followers = await screen.findByRole("list", { name: "フォロワー" });
    expect(within(followers).getByRole("button", { name: "フォロー" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/users/sato/followers");
  });
});

/** A23 を呼んだときの「METHOD /path」（偽のサーバーの override のキー） */
const searchPath = (q: string, page?: number) =>
  `GET /api/users?${new URLSearchParams(page ? { q, page: String(page) } : { q })}`;

describe("S8 ユーザー検索", () => {
  it("T14 ヘッダーの 🔍 から開き、ユーザー名の一部で探すと結果が出る。URL にキーワードが入り、自分の行にはフォローボタンを出さない", async () => {
    const server = fakeServer({ access: true, refresh: true });
    // 先頭の @ は除いて頼む
    server.override[searchPath("yama")] = () =>
      json(200, {
        items: [
          summary({ username: "yamada", displayName: "山田 太郎", me: true }),
          summary({ username: "koyama", displayName: "小山", bio: "1行目\n2行目" }),
        ],
        nextPage: null,
      });
    server.override["PUT /api/users/koyama/follow"] = () => json(200, { followedByMe: true, followerCount: 1 });
    const user = userEvent.setup();
    renderAt("/");
    await findTimeline();

    await user.click(screen.getByRole("link", { name: "ユーザー検索" }));
    expect(await screen.findByRole("heading", { name: "ユーザー検索" })).toBeInTheDocument();
    expect(screen.getByText("ユーザー名（@ のあとの部分）の一部を入力して検索します")).toBeInTheDocument();

    // 入力のたびには探さない
    await user.type(screen.getByRole("searchbox", { name: "ユーザー名で検索" }), "@yama");
    expect(server.calls.some((c) => c.path.startsWith("/api/users?"))).toBe(false);
    await user.keyboard("{Enter}");

    expect(await screen.findByRole("heading", { name: "「yama」の検索結果" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent("/search?q=%40yama");
    const rows = within(await screen.findByRole("list", { name: "検索結果" })).getAllByRole("listitem");
    expect(rows).toHaveLength(2);
    expect(within(rows[0]).queryByRole("button")).not.toBeInTheDocument();
    // 自己紹介は1行目だけ
    expect(rows[1]).toHaveTextContent("1行目");
    expect(rows[1]).not.toHaveTextContent("2行目");

    // 結果からそのままフォローできる（F9-2）
    await user.click(within(rows[1]).getByRole("button", { name: "フォロー" }));
    expect(await within(rows[1]).findByRole("button", { name: "フォロー中" })).toBeInTheDocument();
  });

  // キーワードがない・正しくないときは検索の API を呼ばないので、それとは別にログインを確かめる
  it.each(["/search", "/search?q=", "/search?q=yama"])("ログインしていなければ、%s を開いてもログイン画面へ移る", async (path) => {
    const server = fakeServer();
    server.override[searchPath("yama")] = () => json(401, { error: "ログインしてください" });
    renderAt(path);

    expect(await screen.findByRole("button", { name: "ログイン" })).toBeInTheDocument();
    expect(screen.getByTestId("url")).toHaveTextContent(/^\/login$/);
  });

  it("見つからないときは「『キーワード』に一致するユーザーは見つかりませんでした」と出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override[searchPath("nobody")] = () => json(200, { items: [], nextPage: null });
    renderAt("/search?q=nobody");

    expect(await screen.findByText("「nobody」に一致するユーザーは見つかりませんでした")).toBeInTheDocument();
    expect(screen.getByRole("searchbox", { name: "ユーザー名で検索" })).toHaveValue("nobody");
  });

  it("キーワードが @ だけ・16文字のときは、サーバーに頼まずにエラーを出す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/search");
    await screen.findByRole("heading", { name: "ユーザー検索" });

    await user.type(screen.getByRole("searchbox", { name: "ユーザー名で検索" }), "@{Enter}");
    expect(await screen.findByRole("alert")).toHaveTextContent("@ を除いて1〜15文字で入力してください");

    await user.clear(screen.getByRole("searchbox", { name: "ユーザー名で検索" }));
    await user.type(screen.getByRole("searchbox", { name: "ユーザー名で検索" }), `${"a".repeat(16)}{Enter}`);
    expect(await screen.findByRole("alert")).toHaveTextContent("@ を除いて1〜15文字で入力してください");
    expect(server.calls.some((c) => c.path.startsWith("/api/users?"))).toBe(false);
  });

  it("20件より多いときは「もっと見る」で続きを読む", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const page1 = Array.from({ length: 20 }, (_, i) => summary({ username: `user${i}`, displayName: `ユーザー${i}` }));
    server.override[searchPath("user")] = () => json(200, { items: page1, nextPage: 2 });
    server.override[searchPath("user", 2)] = () =>
      json(200, { items: [summary({ username: "user20", displayName: "ユーザー20" })], nextPage: null });
    const user = userEvent.setup();
    renderAt("/search?q=user");

    const list = await screen.findByRole("list", { name: "検索結果" });
    expect(within(list).getAllByRole("listitem")).toHaveLength(20);
    await user.click(screen.getByRole("button", { name: "もっと見る" }));

    await waitFor(() => expect(within(list).getAllByRole("listitem")).toHaveLength(21));
    expect(screen.queryByRole("button", { name: "もっと見る" })).not.toBeInTheDocument();
  });

  it("続けて探したあと「←」で戻ると、前のキーワードと結果に戻る", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override[searchPath("sato")] = () => json(200, { items: [summary({ username: "sato", displayName: "佐藤" })], nextPage: null });
    server.override[searchPath("suzuki")] = () =>
      json(200, { items: [summary({ username: "suzuki", displayName: "鈴木" })], nextPage: null });
    const user = userEvent.setup();
    renderAt("/search?q=sato");
    await screen.findByRole("heading", { name: "「sato」の検索結果" });

    const box = screen.getByRole("searchbox", { name: "ユーザー名で検索" });
    await user.clear(box);
    await user.type(box, "suzuki{Enter}");
    expect(await screen.findByRole("heading", { name: "「suzuki」の検索結果" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "戻る" }));
    expect(await screen.findByRole("heading", { name: "「sato」の検索結果" })).toBeInTheDocument();
    expect(screen.getByRole("searchbox", { name: "ユーザー名で検索" })).toHaveValue("sato");
    expect(screen.getByRole("list", { name: "検索結果" })).toHaveTextContent("佐藤");
  });

  it("通信に失敗したあと、同じキーワードでもう一度「検索」を押すと読み込み直す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    let tries = 0;
    server.override[searchPath("sato")] = () => {
      tries++;
      return tries === 1
        ? Promise.reject(new TypeError("Failed to fetch"))
        : json(200, { items: [summary({ username: "sato", displayName: "佐藤" })], nextPage: null });
    };
    const user = userEvent.setup();
    renderAt("/search?q=sato");

    expect(await screen.findByRole("alert")).toHaveTextContent("通信に失敗しました");
    await user.click(screen.getByRole("button", { name: "検索" }));

    expect(await screen.findByRole("list", { name: "検索結果" })).toHaveTextContent("佐藤");
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(server.calls.filter((c) => c.path === "/api/users?q=sato")).toHaveLength(2);
  });

  it("「もっと見る」を読み込んでいるあいだに検索し直したら、その失敗を新しい結果に出さない", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const page1 = Array.from({ length: 20 }, (_, i) => summary({ username: `user${i}`, displayName: `ユーザー${i}` }));
    server.override[searchPath("user")] = () => json(200, { items: page1, nextPage: 2 });
    // 続きの返事を待たせて、そのあいだに別のキーワードで検索する。そのあと通信の失敗にする
    const pending: { fail?: () => void } = {};
    server.override[searchPath("user", 2)] = () =>
      new Promise((_, reject) => {
        pending.fail = () => reject(new TypeError("Failed to fetch"));
      });
    server.override[searchPath("sato")] = () => json(200, { items: [summary({ username: "sato", displayName: "佐藤" })], nextPage: null });
    const user = userEvent.setup();
    renderAt("/search?q=user");

    await screen.findByRole("list", { name: "検索結果" });
    await user.click(screen.getByRole("button", { name: "もっと見る" }));
    const box = screen.getByRole("searchbox", { name: "ユーザー名で検索" });
    await user.clear(box);
    await user.type(box, "sato{Enter}");
    expect(await screen.findByRole("list", { name: "検索結果" })).toHaveTextContent("佐藤");

    await act(async () => pending.fail?.());
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(screen.getByRole("list", { name: "検索結果" })).toHaveTextContent("佐藤");
  });
});

/** テスト用の PNG（中身は 0 で埋める。形式はブラウザが決めた type で確かめる） */
const png = (name: string, size = 10) => new File([new Uint8Array(size)], name, { type: "image/png" });

/** 投稿フォームのファイルの欄（「画像」ボタンで開く、見えない欄）に画像を選ぶ */
async function pick(user: ReturnType<typeof userEvent.setup>, files: File[]) {
  await user.upload(screen.getByLabelText("画像を選ぶ"), files);
}

/** 送った画像のファイル名を、送った順に */
function sentImageNames(calls: Call[]) {
  const body = calls.find((c) => c.method === "POST" && c.path === "/api/posts")?.body as { images?: File[] };
  return (body.images ?? []).map((file) => file.name);
}

describe("画像（F4）", () => {
  // jsdom にはプレビュー用の URL を作る仕組みがないので、決まった形の URL を返す
  let objectUrls = 0;
  beforeEach(() => {
    URL.createObjectURL = vi.fn<(file: Blob) => string>(() => `blob:preview-${++objectUrls}`);
    URL.revokeObjectURL = vi.fn<(url: string) => void>();
  });

  it("T8 画像を4枚選ぶとプレビューが出て「画像」を押せなくなり、投稿すると選んだ順に送って、4枚の画像付きで表示する", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["POST /api/posts"] = (body) => {
      const b = body as { body: string; images: File[] };
      const images = b.images.map((_, i) => ({ url: `https://images.example.test/${i + 1}.png`, position: i + 1 }));
      return json(201, makePost({ author: YAMADA, body: b.body, images, mine: true, createdAt: new Date().toISOString() }));
    };
    const user = userEvent.setup();
    renderAt("/");

    await user.type(await screen.findByLabelText("投稿の本文"), "4枚の写真");
    await pick(user, [png("1.png"), png("2.png"), png("3.png"), png("4.png")]);

    const previews = screen.getByRole("list", { name: "選んだ画像" });
    expect(within(previews).getAllByRole("img").map((img) => img.getAttribute("alt"))).toEqual([
      "選んだ画像 1",
      "選んだ画像 2",
      "選んだ画像 3",
      "選んだ画像 4",
    ]);
    // 5枚目は選べない
    expect(screen.getByRole("button", { name: "画像" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "投稿" }));

    const article = (await screen.findByText("4枚の写真")).closest("article")!;
    const shown = within(article).getAllByRole("img", { name: /投稿の画像/ });
    expect(shown.map((img) => img.getAttribute("alt"))).toEqual([
      "投稿の画像 1/4",
      "投稿の画像 2/4",
      "投稿の画像 3/4",
      "投稿の画像 4/4",
    ]);
    expect(shown[0]).toHaveAttribute("src", "https://images.example.test/1.png");
    expect(sentImageNames(server.calls)).toEqual(["1.png", "2.png", "3.png", "4.png"]);
    // 投稿したらフォームは空に戻り、プレビュー用の URL も手放す
    expect(screen.queryByRole("list", { name: "選んだ画像" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "画像" })).toBeEnabled();
    expect(URL.revokeObjectURL).toHaveBeenCalledTimes(4);
  });

  it("一度に5枚選んだら4枚だけ付けて、4枚までと知らせる", async () => {
    fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/");

    await screen.findByLabelText("投稿の本文");
    await pick(user, ["1", "2", "3", "4", "5"].map((n) => png(`${n}.png`)));

    expect(screen.getByRole("alert")).toHaveTextContent("画像は4枚まで付けられます");
    expect(within(screen.getByRole("list", { name: "選んだ画像" })).getAllByRole("img")).toHaveLength(4);
  });

  it("T9 決めた形式以外のファイルや5MBを超える画像は、理由を出して付けない", async () => {
    fakeServer({ access: true, refresh: true });
    // ファイルの欄の accept（画像だけ）を無視して、どんなファイルでも選べるようにする
    const user = userEvent.setup({ applyAccept: false });
    renderAt("/");

    await screen.findByLabelText("投稿の本文");
    await pick(user, [new File(["text"], "memo.txt", { type: "text/plain" })]);
    expect(screen.getByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
    expect(screen.queryByRole("list", { name: "選んだ画像" })).not.toBeInTheDocument();

    await pick(user, [png("big.png", 5 * 1024 * 1024 + 1)]);
    expect(screen.getByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
    expect(screen.queryByRole("list", { name: "選んだ画像" })).not.toBeInTheDocument();

    // 5MB ちょうどは付けられる。付けられたらエラーは消える
    await pick(user, [png("max.png", 5 * 1024 * 1024)]);
    expect(within(screen.getByRole("list", { name: "選んだ画像" })).getAllByRole("img")).toHaveLength(1);
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("プレビューから1枚ずつ外せて、外した画像は送らない", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const user = userEvent.setup();
    renderAt("/");

    await user.type(await screen.findByLabelText("投稿の本文"), "2枚だけ");
    await pick(user, [png("a.png"), png("b.png"), png("c.png")]);
    await user.click(screen.getByRole("button", { name: "画像 2 を外す" }));

    expect(within(screen.getByRole("list", { name: "選んだ画像" })).getAllByRole("img")).toHaveLength(2);
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:preview-" + (objectUrls - 1));
    await user.click(screen.getByRole("button", { name: "投稿" }));
    await screen.findByText("2枚だけ");
    expect(sentImageNames(server.calls)).toEqual(["a.png", "c.png"]);
  });

  it("送っているあいだは、画像の「×」を押せない", async () => {
    const server = fakeServer({ access: true, refresh: true });
    // 返事を待たせて、送っているあいだの表示を確かめる
    const pending: { done?: () => void } = {};
    server.override["POST /api/posts"] = (body) =>
      new Promise((resolve) => {
        const b = body as { body: string };
        pending.done = () => resolve(json(201, makePost({ author: YAMADA, body: b.body, mine: true, createdAt: new Date().toISOString() })));
      });
    const user = userEvent.setup();
    renderAt("/");

    await user.type(await screen.findByLabelText("投稿の本文"), "送信中");
    await pick(user, [png("a.png"), png("b.png")]);
    await user.click(screen.getByRole("button", { name: "投稿" }));

    expect(screen.getByRole("button", { name: "画像 1 を外す" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "画像 2 を外す" })).toBeDisabled();

    await act(async () => pending.done?.());
    expect(await screen.findByText("送信中")).toBeInTheDocument();
    expect(sentImageNames(server.calls)).toEqual(["a.png", "b.png"]);
  });

  it("サーバーが画像を断ったら理由を出し、本文と画像は残す", async () => {
    const server = fakeServer({ access: true, refresh: true });
    server.override["POST /api/posts"] = () => json(413, { error: "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください" });
    const user = userEvent.setup();
    renderAt("/");

    const input = await screen.findByLabelText("投稿の本文");
    await user.type(input, "断られる");
    await pick(user, [png("a.png")]);
    await user.click(screen.getByRole("button", { name: "投稿" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください");
    expect(input).toHaveValue("断られる");
    expect(within(screen.getByRole("list", { name: "選んだ画像" })).getAllByRole("img")).toHaveLength(1);
  });

  it("タイムラインの画像を押すと大きく表示し、「閉じる」で閉じる", async () => {
    const server = fakeServer({ access: true, refresh: true });
    const images = [
      { url: "https://images.example.test/a.png", position: 1 },
      { url: "https://images.example.test/b.png", position: 2 },
    ];
    server.override["GET /api/posts?tab=all"] = () => json(200, { items: [makePost({ images })], nextCursor: null });
    const user = userEvent.setup();
    renderAt("/");

    await user.click(await screen.findByRole("button", { name: "投稿の画像 2/2を拡大する" }));

    const dialog = await screen.findByRole("dialog", { name: "投稿の画像 2/2" });
    expect(within(dialog).getByRole("img", { name: "投稿の画像 2/2" })).toHaveAttribute("src", "https://images.example.test/b.png");
    // 拡大しても、投稿詳細には移らない
    expect(screen.getByTestId("url")).toHaveTextContent(/^\/$/);
    await user.click(within(dialog).getByRole("button", { name: "閉じる" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });
});
