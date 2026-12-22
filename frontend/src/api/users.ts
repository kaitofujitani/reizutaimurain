// ユーザー・フォローの API（docs/api.md の A15〜A23）。ユーザー名は大文字と小文字を区別しない
import type { Me, Page, Post, ProfileInput, SearchPage, UserProfile, UserSummary } from "../types";
import { request } from "./client";

/** A19・A20 の返す内容：変えたあとの状態と、相手のフォロワー数 */
export interface FollowState {
  followedByMe: boolean;
  followerCount: number;
}

/** フォロー中（following）・フォロワー（followers）の一覧 */
export type FollowListKind = "following" | "followers";

const userPath = (username: string) => `/api/users/${encodeURIComponent(username)}`;
const withCursor = (path: string, cursor?: string | null) =>
  cursor ? `${path}?${new URLSearchParams({ cursor })}` : path;

export const usersApi = {
  /** A15 プロフィール。いなければ 404（「このユーザーは見つかりませんでした」） */
  profile: (username: string) => request<UserProfile>("GET", userPath(username)),
  /** A16 ユーザーの投稿の一覧（新しい順に20件） */
  posts: (username: string, cursor?: string | null) =>
    request<Page<Post>>("GET", withCursor(`${userPath(username)}/posts`, cursor)),
  /** A17 自分の表示名・自己紹介を変える。ルール違反は 400（fields に欄ごとの理由） */
  updateProfile: (input: ProfileInput) => request<Me>("PATCH", "/api/me/profile", input),
  /** A18 自分のアイコンを変える。multipart/form-data の image に1枚。形式違いは 400、5MB 超は 413 */
  updateAvatar: (image: File) => {
    const form = new FormData();
    form.append("image", image);
    return request<Me>("PUT", "/api/me/avatar", form);
  },
  /** A19 フォローする（何度呼んでも結果が同じ） */
  follow: (username: string) => request<FollowState>("PUT", `${userPath(username)}/follow`),
  /** A20 フォローを解除する */
  unfollow: (username: string) => request<FollowState>("DELETE", `${userPath(username)}/follow`),
  /** A21・A22 フォロー中・フォロワーの一覧（新しくフォローした順に20件） */
  follows: (username: string, kind: FollowListKind, cursor?: string | null) =>
    request<Page<UserSummary>>("GET", withCursor(`${userPath(username)}/${kind}`, cursor)),
  /** A23 ユーザー検索（ユーザー名の部分一致。20件ずつ、続きは page） */
  search: (q: string, page = 1) =>
    request<SearchPage>("GET", `/api/users?${new URLSearchParams(page > 1 ? { q, page: String(page) } : { q })}`),
};
