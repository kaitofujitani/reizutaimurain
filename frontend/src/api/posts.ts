// 投稿・タイムラインの API（docs/api.md の A5・A6）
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
};
