// API でやりとりするデータの型（docs/api.md）

/** A4 ログイン中のユーザー（A1・A2 も同じ形で返す） */
export interface Me {
  username: string;
  displayName: string;
  avatarUrl: string | null;
  /** 自己紹介。まだ書いていなければ null */
  bio: string | null;
}

/** A1 ユーザー登録で送る内容 */
export interface SignupInput {
  username: string;
  displayName: string;
  email: string;
  password: string;
}

/** A2 ログインで送る内容 */
export interface LoginInput {
  email: string;
  password: string;
}
