// いいねの API（docs/api.md の A13・A14）。何度呼んでも結果が同じ（すでにいいね済みでもエラーにならない）
import { request } from "./client";

/** A13・A14 の返す内容：変えたあとのいいね数と状態 */
export interface LikeState {
  likeCount: number;
  likedByMe: boolean;
}

export const likesApi = {
  /** A13 いいねする */
  like: (postId: number) => request<LikeState>("PUT", `/api/posts/${postId}/like`),
  /** A14 いいねを取り消す */
  unlike: (postId: number) => request<LikeState>("DELETE", `/api/posts/${postId}/like`),
};
