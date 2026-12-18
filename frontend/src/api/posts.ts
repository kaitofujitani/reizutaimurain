// 投稿・タイムラインの API（docs/api.md の A5〜A9）
import type { Page, Post, TimelineTab } from "../types";
import { request } from "./client";

export const postsApi = {
  /** A5 タイムライン。cursor は前回の nextCursor（最初は省く） */
  timeline: (tab: TimelineTab, cursor?: string | null) => {
    const params = new URLSearchParams({ tab });
    if (cursor) params.set("cursor", cursor);
    return request<Page<Post>>("GET", `/api/posts?${params}`);
  },
  /** A6 投稿する。multipart/form-data で送る（画像は F4 で足す） */
  create: (body: string) => {
    const form = new FormData();
    form.append("body", body);
    return request<Post>("POST", "/api/posts", form);
  },
  /** A7 投稿を1件取得する。なければ 404（「この投稿は削除されました」） */
  get: (id: number) => request<Post>("GET", `/api/posts/${id}`),
  /** A8 本文を編集する。本文が今と同じなら、サーバーは何も変えずに今の投稿を返す */
  update: (id: number, body: string) => request<Post>("PATCH", `/api/posts/${id}`, { body }),
  /** A9 投稿を削除する */
  remove: (id: number) => request<void>("DELETE", `/api/posts/${id}`),
};
