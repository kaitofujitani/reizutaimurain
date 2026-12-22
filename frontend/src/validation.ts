// 入力のルール（docs/features/f1-auth.md・f3-post.md・f7-profile.md「4. 入力のルール」、f9-user-search.md「4. 検索のルール」）。問題がなければ null を返す。
// サーバーも同じルールで確かめる（backend の SignupRequest・UpdateProfileRequest）。重複（すでに使われています）はサーバーだけが確かめる

const segmenter = new Intl.Segmenter("ja", { granularity: "grapheme" });

/** 見た目の1文字を1文字として数える（絵文字や結合文字も1文字） */
export function charCount(text: string): number {
  return [...segmenter.segment(text)].length;
}

export function validateUsername(value: string): string | null {
  return /^[A-Za-z0-9_]{3,15}$/.test(value) ? null : "3〜15文字の英数字と _ で入力してください";
}

/** 前後の空白は除いて数える */
export function validateDisplayName(value: string): string | null {
  const count = charCount(value.trim());
  return count >= 1 && count <= 50 ? null : "1〜50文字で入力してください";
}

export function validateEmail(value: string): string | null {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value) && value.length <= 255
    ? null
    : "メールアドレスの形で入力してください";
}

/** 8文字以上、72バイト以下（BCrypt の上限） */
export function validatePassword(value: string): string | null {
  if (value.length < 8) return "8文字以上で入力してください";
  if (new TextEncoder().encode(value).length > 72) return "長すぎます（半角72文字まで）";
  return null;
}

/** 検索のキーワードの上限（ユーザー名の最大の長さ。docs/features/f9-user-search.md「4. 検索のルール」） */
export const MAX_SEARCH_LENGTH = 15;

/** 検索のキーワード。前後の空白と先頭の @ を除く */
export function searchKeyword(value: string): string {
  return value.trim().replace(/^@/, "");
}

/** キーワード（searchKeyword のあと）が1〜15文字か */
export function validateSearchKeyword(keyword: string): string | null {
  const count = charCount(keyword);
  return count >= 1 && count <= MAX_SEARCH_LENGTH ? null : "@ を除いて1〜15文字で入力してください";
}

/** 自己紹介の上限（docs/features/f7-profile.md「4. 入力のルール」） */
export const MAX_BIO_LENGTH = 160;

/** 自己紹介は0〜160文字。改行してよい（サーバーは前後の空白を除いて数えるので、入力どおりに数えれば食い違わない） */
export function validateBio(value: string): string | null {
  return charCount(value) <= MAX_BIO_LENGTH ? null : "160文字までで入力してください";
}

/** 投稿・コメントの本文の上限（docs/features/f3-post.md「4. 入力のルール」） */
export const MAX_POST_LENGTH = 280;

/** 投稿できる本文か。1〜280文字で、空白と改行だけは空として扱う（数えるのは入力どおりの文字数） */
export function isValidPostBody(value: string): boolean {
  return value.trim() !== "" && charCount(value) <= MAX_POST_LENGTH;
}

/** 1つの投稿に付けられる画像の枚数（docs/features/f4-image.md「4. 入力のルール」） */
export const MAX_IMAGES = 4;
/** 画像1枚の大きさの上限（5MB） */
export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
/** 付けられる画像の形式（JPEG・PNG・GIF・WebP） */
export const IMAGE_TYPES = ["image/jpeg", "image/png", "image/gif", "image/webp"];
export const IMAGE_MESSAGE = "JPEG・PNG・GIF・WebP の、5MB までの画像を選んでください";

/** 画像を付けられるか。画面ではブラウザが決めた形式と大きさで確かめる（ファイルの中身の形式はサーバーが確かめる） */
export function validateImage(file: File): string | null {
  return IMAGE_TYPES.includes(file.type) && file.size <= MAX_IMAGE_BYTES ? null : IMAGE_MESSAGE;
}
