// API を呼ぶ共通の処理（docs/api.md「2. 共通のルール」「5. ログインの仕組み」）。通信はブラウザ標準の fetch で行う。
// トークンは HttpOnly の Cookie でブラウザが自動で送るので、画面はトークンを持たない・保存しない。

/** サーバーにつながらないときの表示（docs/screens.md「4. うまくいかなかったときの表示」） */
export const NETWORK_ERROR_MESSAGE = "通信に失敗しました。時間をおいてもう一度お試しください";

/** API がエラーを返したとき。status が 0 のときは通信そのものができなかった */
export class ApiError extends Error {
  readonly status: number;
  /** 入力欄ごとのエラー（ユーザー登録など。docs/api.md「2.1 エラーの形」） */
  readonly fields: Record<string, string>;

  constructor(status: number, message: string, fields: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.fields = fields;
  }
}

const XSRF_COOKIE = "XSRF-TOKEN";

/** CSRF 対策のトークン。サーバーが Cookie XSRF-TOKEN で渡してくる（docs/api.md「5.2」） */
function xsrfToken(): string | undefined {
  const pair = document.cookie.split("; ").find((c) => c.startsWith(`${XSRF_COOKIE}=`));
  return pair ? decodeURIComponent(pair.slice(XSRF_COOKIE.length + 1)) : undefined;
}

/** body が FormData なら multipart/form-data（投稿など）、それ以外は JSON で送る */
async function send(method: string, path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = {};
  const isForm = body instanceof FormData;
  // FormData のときは Content-Type を付けない（区切りの文字列をブラウザが付ける）
  if (body !== undefined && !isForm) headers["Content-Type"] = "application/json";
  if (method !== "GET") {
    // CSRF のトークンをまだ受け取っていなければ、A4 を呼んで受け取る（A4 はログインしていなくても Cookie を渡す）
    if (!xsrfToken()) await fetch("/api/me", { credentials: "same-origin" }).catch(() => undefined);
    const token = xsrfToken();
    if (token) headers["X-XSRF-TOKEN"] = token;
  }
  try {
    return await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      credentials: "same-origin",
    });
  } catch {
    throw new ApiError(0, NETWORK_ERROR_MESSAGE);
  }
}

// 再発行（A24）を同時に何度も呼ばないよう、実行中のものを使い回す
let refreshing: Promise<boolean> | null = null;

/** A24：リフレッシュトークンで2つのトークンを作り直す。成功したら true */
function refreshTokens(): Promise<boolean> {
  refreshing ??= send("POST", "/api/auth/refresh")
    .then((res) => res.ok)
    .catch(() => false)
    .finally(() => {
      refreshing = null;
    });
  return refreshing;
}

async function toError(res: Response): Promise<ApiError> {
  try {
    const data = (await res.json()) as { error?: string; fields?: Record<string, string> };
    if (data.error) return new ApiError(res.status, data.error, data.fields);
  } catch {
    // 本文が JSON でない（開発中にサーバーが止まっていて Vite が返したエラーなど）
  }
  return new ApiError(res.status, res.status >= 500 ? NETWORK_ERROR_MESSAGE : "エラーが起きました");
}

/**
 * API を呼ぶ。GET 以外は CSRF 対策のトークンをヘッダーに付ける。
 * 401 が返ったら（アクセストークンの期限切れなど）、トークンを再発行して1回だけ呼び直す。
 * 再発行もできなければ 401 の ApiError になる（呼んだ画面がログイン画面へ移る）
 */
export async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  let res = await send(method, path, body);
  // ログイン・登録・再発行・ログアウトは、再発行しても結果が変わらないので呼び直さない
  if (res.status === 401 && !path.startsWith("/api/auth/") && (await refreshTokens())) {
    res = await send(method, path, body);
  }
  if (!res.ok) throw await toError(res);
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}
