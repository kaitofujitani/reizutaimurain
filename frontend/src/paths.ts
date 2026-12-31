// 画面の URL（docs/screens.md「1.1 画面一覧」）

/** S5 プロフィール */
export const profilePath = (username: string) => `/users/${encodeURIComponent(username)}`;

// CI が失敗したらマージできないことの確認用（マージしない）
debugger;
