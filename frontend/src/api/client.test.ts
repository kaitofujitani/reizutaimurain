// API を呼ぶ共通の処理のテスト（docs/api.md「2. 共通のルール」「5. ログインの仕組み」）
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, NETWORK_ERROR_MESSAGE, request } from "./client";

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status });
const fetchMock = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>();
const paths = () => fetchMock.mock.calls.map(([path, init]) => `${init?.method ?? "GET"} ${path}`);
const headers = (call: number) => fetchMock.mock.calls[call][1]?.headers as Record<string, string>;

/** 失敗した request の ApiError を取り出す */
const failure = async (promise: Promise<unknown>) => {
  const error = await promise.then(
    () => undefined,
    (e: unknown) => e,
  );
  expect(error).toBeInstanceOf(ApiError);
  return error as ApiError;
};

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
  document.cookie = "XSRF-TOKEN=token-1";
});

describe("送り方", () => {
  it("GET は CSRF のトークンを付けず、返ってきた JSON を渡す", async () => {
    fetchMock.mockResolvedValue(json(200, { id: 1 }));

    await expect(request("GET", "/api/posts/1")).resolves.toEqual({ id: 1 });
    expect(headers(0)).toEqual({});
  });

  it("GET 以外は CSRF のトークンを付け、本文を JSON で送る。204 なら何も返さない", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

    await expect(request("PATCH", "/api/posts/1", { body: "本文" })).resolves.toBeUndefined();
    expect(headers(0)).toEqual({ "Content-Type": "application/json", "X-XSRF-TOKEN": "token-1" });
    expect(fetchMock.mock.calls[0][1]?.body).toBe('{"body":"本文"}');
  });

  it("FormData はそのまま送り、Content-Type はブラウザに任せる", async () => {
    fetchMock.mockResolvedValue(json(201, {}));
    const form = new FormData();

    await request("POST", "/api/posts", form);

    expect(fetchMock.mock.calls[0][1]?.body).toBe(form);
    expect(headers(0)).toEqual({ "X-XSRF-TOKEN": "token-1" });
  });

  it("CSRF のトークンがまだなければ、先に受け取ってから送る", async () => {
    document.cookie = "XSRF-TOKEN=; max-age=0";
    fetchMock.mockImplementation(async (path) => {
      if (path === "/api/me") document.cookie = "XSRF-TOKEN=fresh";
      return json(200, {});
    });

    await request("PUT", "/api/posts/1/like");

    expect(paths()).toEqual(["GET /api/me", "PUT /api/posts/1/like"]);
    expect(headers(1)["X-XSRF-TOKEN"]).toBe("fresh");
  });
});

describe("401 のとき", () => {
  it("トークンを再発行して、1回だけ呼び直す", async () => {
    fetchMock
      .mockResolvedValueOnce(json(401, { error: "ログインしてください" }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(json(200, { id: 1 }));

    await expect(request("GET", "/api/posts/1")).resolves.toEqual({ id: 1 });
    expect(paths()).toEqual(["GET /api/posts/1", "POST /api/auth/refresh", "GET /api/posts/1"]);
  });

  it("再発行もできなければ、呼び直さずに 401 のエラーにする", async () => {
    fetchMock.mockImplementation(async () => json(401, { error: "ログインしてください" }));

    expect((await failure(request("GET", "/api/posts/1"))).status).toBe(401);
    expect(paths()).toEqual(["GET /api/posts/1", "POST /api/auth/refresh"]);
  });

  it("ログインの失敗では再発行しない", async () => {
    fetchMock.mockResolvedValue(json(401, { error: "メールアドレスまたはパスワードが違います" }));

    const error = await failure(request("POST", "/api/auth/login", {}));

    expect(error.message).toBe("メールアドレスまたはパスワードが違います");
    expect(paths()).toEqual(["POST /api/auth/login"]);
  });

  it("同時に2つの API が 401 になっても、再発行は1回だけ", async () => {
    let refreshed = false;
    fetchMock.mockImplementation(async (path) => {
      if (path === "/api/auth/refresh") {
        refreshed = true;
        return new Response(null, { status: 204 });
      }
      return refreshed ? json(200, {}) : json(401, {});
    });

    await Promise.all([request("GET", "/api/a"), request("GET", "/api/b")]);

    expect(paths().filter((path) => path === "POST /api/auth/refresh")).toHaveLength(1);
  });
});

describe("エラー", () => {
  it("サーバーの文言と、欄ごとの理由を渡す", async () => {
    fetchMock.mockResolvedValue(json(400, { error: "入力に誤りがあります", fields: { bio: "長すぎます" } }));

    const error = await failure(request("PATCH", "/api/me/profile", {}));

    expect(error).toMatchObject({ status: 400, message: "入力に誤りがあります", fields: { bio: "長すぎます" } });
  });

  it("理由の付いていない 400 番台は、決まった文言にする", async () => {
    fetchMock.mockResolvedValue(json(400, {}));

    expect(await failure(request("GET", "/api/me"))).toMatchObject({ status: 400, message: "エラーが起きました" });
  });

  it("サーバーにつながらなければ、status 0 と通信の失敗の文言", async () => {
    fetchMock.mockRejectedValue(new TypeError("Failed to fetch"));

    expect(await failure(request("GET", "/api/me"))).toMatchObject({ status: 0, message: NETWORK_ERROR_MESSAGE });
  });

  it("JSON でない 500 番台は、通信の失敗の文言にする", async () => {
    fetchMock.mockResolvedValue(new Response("<html>", { status: 502 }));

    expect(await failure(request("GET", "/api/me"))).toMatchObject({ status: 502, message: NETWORK_ERROR_MESSAGE });
  });
});
