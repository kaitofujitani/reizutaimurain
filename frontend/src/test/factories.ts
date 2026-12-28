// 部品ごとのテストで使うデータ。確かめたい項目だけを overrides で変える
import type { Comment, Me, Post, UserSummary } from "../types";

export const YAMADA: Me = { username: "yamada", displayName: "山田 太郎", avatarUrl: null, bio: null };
const SATO = { username: "sato", displayName: "佐藤 花子", avatarUrl: null };

export const makePost = (overrides: Partial<Post> = {}): Post => ({
  id: 10,
  author: SATO,
  body: "こんにちは",
  images: [],
  commentCount: 0,
  likeCount: 0,
  likedByMe: false,
  mine: false,
  createdAt: "2026-12-11T01:00:00Z",
  editedAt: null,
  ...overrides,
});

export const makeComment = (overrides: Partial<Comment> = {}): Comment => ({
  id: 100,
  postId: 10,
  author: SATO,
  body: "コメントです",
  mine: false,
  createdAt: "2026-12-11T01:00:00Z",
  ...overrides,
});

export const makeUser = (overrides: Partial<UserSummary> = {}): UserSummary => ({
  ...SATO,
  bio: null,
  followedByMe: false,
  me: false,
  ...overrides,
});
