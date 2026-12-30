// API の呼び出し。画面の frontend/src/api/client.ts と同じく、CSRF のトークンを付け、401 なら再発行（A24）して1回だけ呼び直す。
// トークンの Cookie は k6 の Cookie 入れ（仮想ユーザーごと）が持つ
import http from "k6/http";
import type { RefinedResponse } from "k6/http";
import { check } from "k6";
import { API_URL, PASSWORD, email } from "./config.ts";

type Res = RefinedResponse<"text">;
type Method = "GET" | "POST" | "PUT" | "DELETE";
/** 結果を分けて集計するための種類 */
type Kind = "read" | "write" | "login" | "session";

interface Options {
  /** レポートでの名前。URL の id ごとに分かれないように付ける */
  name: string;
  kind: Kind;
  body?: string;
  contentType?: string;
  /** 失敗と数えない状態コード。省略すると 200〜399 */
  expected?: ReturnType<typeof http.expectedStatuses>;
}

const OK = http.expectedStatuses({ min: 200, max: 399 });
/** 期限切れの 401 は、再発行して呼び直せば正常なので失敗に数えない */
const OK_OR_EXPIRED = http.expectedStatuses({ min: 200, max: 399 }, 401);

function send(method: Method, path: string, options: Options): Res {
  const headers: Record<string, string> = {};
  if (options.body !== undefined) headers["Content-Type"] = options.contentType ?? "application/json";
  if (method !== "GET") {
    const token = http.cookieJar().cookiesForURL(`${API_URL}/`)["XSRF-TOKEN"]?.[0];
    if (token) headers["X-XSRF-TOKEN"] = token;
  }
  return http.request(method, `${API_URL}${path}`, options.body ?? null, {
    headers,
    tags: { name: options.name, kind: options.kind },
    responseCallback: options.expected ?? OK,
    responseType: "text",
  });
}

/** ログインが要る API を呼ぶ */
export function call(method: Method, path: string, options: Options): Res {
  let res = send(method, path, { ...options, expected: OK_OR_EXPIRED });
  if (res.status === 401) {
    send("POST", "/api/auth/refresh", { name: "A24 再発行", kind: "session" });
    res = send(method, path, options);
  }
  check(res, { "2xx が返る": (r) => r.status >= 200 && r.status < 300 });
  return res;
}

/** 画面と同じく、A4 で CSRF のトークンを受け取ってからログインする。n は seed.sql のユーザーの番号 */
export function login(n: number, kind: "login" | "session"): boolean {
  send("GET", "/api/me", { name: "A4 ログイン中のユーザー", kind: "session", expected: OK_OR_EXPIRED });
  const res = send("POST", "/api/auth/login", {
    name: "A2 ログイン",
    kind,
    body: JSON.stringify({ email: email(n), password: PASSWORD }),
  });
  return check(res, { "ログインできる": (r) => r.status === 200 });
}
