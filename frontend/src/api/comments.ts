// コメントの API（docs/api.md の A10〜A12）
import type { Comment, Page } from "../types";
import { request } from "./client";

export const commentsApi = {
  /** A10 コメントの一覧（古い順に20件）。cursor は前回の nextCursor（最初は省く） */
  list: (postId: number, cursor?: string | null) => {
    const query = cursor ? `?${new URLSearchParams({ cursor })}` : "";
    return request<Page<Comment>>("GET", `/api/posts/${postId}/comments${query}`);
  },
  /** A11 コメントする */
  create: (postId: number, body: string) => request<Comment>("POST", `/api/posts/${postId}/comments`, { body }),
  /** A12 コメントを削除する（自分のコメントだけ） */
  remove: (commentId: number) => request<void>("DELETE", `/api/comments/${commentId}`),
};
