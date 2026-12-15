// ログインまわりの API（docs/api.md の A1〜A4・A24。A24 は client.ts が自動で呼ぶ）
import type { LoginInput, Me, SignupInput } from "../types";
import { request } from "./client";

export const authApi = {
  /** A1 ユーザー登録。成功するとログインした状態になる */
  signup: (input: SignupInput) => request<Me>("POST", "/api/auth/signup", input),
  /** A2 ログイン */
  login: (input: LoginInput) => request<Me>("POST", "/api/auth/login", input),
  /** A3 ログアウト */
  logout: () => request<void>("POST", "/api/auth/logout"),
  /** A4 ログイン中のユーザー。ログインしていなければ 401 の ApiError */
  me: () => request<Me>("GET", "/api/me"),
};
