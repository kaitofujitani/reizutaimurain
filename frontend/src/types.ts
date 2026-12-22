// API でやりとりするデータの型（docs/api.md）

/** A4 ログイン中のユーザー（A1・A2 も同じ形で返す） */
export interface Me {
  username: string;
  displayName: string;
  avatarUrl: string | null;
  /** 自己紹介。まだ書いていなければ null */
  bio: string | null;
}

/** A17 自分の表示名・自己紹介を変えるときに送る内容（変える項目だけ送る） */
export interface ProfileInput {
  displayName?: string;
  bio?: string;
}

/** A1 ユーザー登録で送る内容 */
export interface SignupInput {
  username: string;
  displayName: string;
  email: string;
  password: string;
}

/** 投稿の作者（docs/api.md「2.4」の Post の author） */
export interface Author {
  username: string;
  displayName: string;
  /** アイコンが未設定なら null（画面が決まった画像を出す） */
  avatarUrl: string | null;
}

/** 投稿（docs/api.md「2.4 よく返すデータの形」の Post）。インプレッション数・リツイートの数は持たない */
export interface Post {
  id: number;
  author: Author;
  body: string;
  images: { url: string; position: number }[];
  commentCount: number;
  likeCount: number;
  likedByMe: boolean;
  /** ログイン中のユーザーの投稿か */
  mine: boolean;
  /** ISO 8601 の UTC */
  createdAt: string;
  /** 編集していなければ null */
  editedAt: string | null;
}

/** コメント（docs/api.md「2.4 よく返すデータの形」の Comment） */
export interface Comment {
  id: number;
  postId: number;
  author: Author;
  body: string;
  /** ログイン中のユーザーのコメントか */
  mine: boolean;
  /** ISO 8601 の UTC */
  createdAt: string;
}

/** 一覧用のユーザー（docs/api.md「2.4」の UserSummary） */
export interface UserSummary {
  username: string;
  displayName: string;
  avatarUrl: string | null;
  bio: string | null;
  /** ログイン中のユーザーがこの人をフォローしているか */
  followedByMe: boolean;
  /** ログイン中のユーザー自身か（自分にはフォローボタンを出さない） */
  me: boolean;
}

/** プロフィール用のユーザー（docs/api.md「2.4」の UserProfile） */
export interface UserProfile extends UserSummary {
  followingCount: number;
  followerCount: number;
}

/** 20件ずつ返す一覧（docs/api.md「2.3」）。nextCursor が null なら続きはない */
export interface Page<T> {
  items: T[];
  nextCursor: string | null;
}

/** A23 ユーザー検索の結果。20件ずつで、nextPage が null なら続きはない */
export interface SearchPage {
  items: UserSummary[];
  nextPage: number | null;
}

/** タイムラインのタブ（「すべて」「フォロー中」） */
export type TimelineTab = "all" | "following";

/** A2 ログインで送る内容 */
export interface LoginInput {
  email: string;
  password: string;
}
