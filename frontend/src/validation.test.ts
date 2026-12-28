// 入力のルールのテスト（docs/features/f1-auth.md・f3-post.md・f4-image.md・f7-profile.md・f9-user-search.md の入力・検索のルール）
import { describe, expect, it } from "vitest";
import {
  IMAGE_MESSAGE,
  MAX_IMAGE_BYTES,
  charCount,
  isValidPostBody,
  searchKeyword,
  validateBio,
  validateDisplayName,
  validateEmail,
  validateImage,
  validatePassword,
  validateSearchKeyword,
  validateUsername,
} from "./validation";

/** 決めた形式と大きさのファイル */
const imageFile = (type: string, size: number) => {
  const f = new File([], "a", { type });
  // 大きなファイルを本当に作らずに、大きさだけを変える
  Object.defineProperty(f, "size", { value: size });
  return f;
};

describe("入力のルール", () => {
  it("文字数は見た目の1文字で数える", () => {
    expect(charCount("あいう")).toBe(3);
    expect(charCount("👨‍👩‍👧")).toBe(1);
  });

  it("ユーザー名は英数字と _ の3〜15文字", () => {
    expect(validateUsername("ab_1")).toBeNull();
    expect(validateUsername("ab")).not.toBeNull();
    expect(validateUsername("abc")).toBeNull();
    expect(validateUsername("a".repeat(15))).toBeNull();
    expect(validateUsername("a".repeat(16))).not.toBeNull();
    expect(validateUsername("やまだ")).not.toBeNull();
  });

  it("表示名は前後の空白を除いて1〜50文字", () => {
    expect(validateDisplayName("  山田  ")).toBeNull();
    expect(validateDisplayName("山")).toBeNull();
    expect(validateDisplayName("   ")).toBe("1〜50文字で入力してください");
    expect(validateDisplayName("👍".repeat(50))).toBeNull();
    expect(validateDisplayName("a".repeat(51))).not.toBeNull();
  });

  it("メールアドレスの形", () => {
    expect(validateEmail("yamada@example.com")).toBeNull();
    expect(validateEmail("yamada@example")).not.toBeNull();
    // 「@example.com」は12文字。合わせて255文字まで
    expect(validateEmail(`${"a".repeat(243)}@example.com`)).toBeNull();
    expect(validateEmail(`${"a".repeat(244)}@example.com`)).not.toBeNull();
  });

  it("パスワードは8文字以上、72バイト以下", () => {
    expect(validatePassword("1234567")).toBe("8文字以上で入力してください");
    expect(validatePassword("12345678")).toBeNull();
    expect(validatePassword("a".repeat(72))).toBeNull();
    expect(validatePassword("a".repeat(73))).toBe("長すぎます（半角72文字まで）");
    // 全角は1文字3バイト
    expect(validatePassword("あ".repeat(25))).toBe("長すぎます（半角72文字まで）");
  });

  it("投稿の本文は1〜280文字で、空白と改行だけは空として扱う", () => {
    expect(isValidPostBody("あ")).toBe(true);
    expect(isValidPostBody("  前後の空白も数える  ")).toBe(true);
    expect(isValidPostBody("")).toBe(false);
    expect(isValidPostBody(" \n\n　")).toBe(false);
    expect(isValidPostBody("あ".repeat(280))).toBe(true);
    expect(isValidPostBody("あ".repeat(281))).toBe(false);
    expect(isValidPostBody("👨‍👩‍👧".repeat(280))).toBe(true);
  });

  it("検索のキーワードは、前後の空白と先頭の @ を1つ除いて1〜15文字", () => {
    expect(searchKeyword("  @yama ")).toBe("yama");
    expect(searchKeyword("ya@ma")).toBe("ya@ma");
    expect(validateSearchKeyword("")).toBe("@ を除いて1〜15文字で入力してください");
    expect(validateSearchKeyword("a")).toBeNull();
    expect(validateSearchKeyword("a".repeat(15))).toBeNull();
    expect(validateSearchKeyword("a".repeat(16))).not.toBeNull();
  });

  it("自己紹介は空でもよく、160文字まで", () => {
    expect(validateBio("")).toBeNull();
    expect(validateBio("あ".repeat(160))).toBeNull();
    expect(validateBio("あ".repeat(161))).toBe("160文字までで入力してください");
  });

  it("画像は決めた形式で、ちょうど5MBまで", () => {
    expect(validateImage(imageFile("image/webp", MAX_IMAGE_BYTES))).toBeNull();
    expect(validateImage(imageFile("image/png", MAX_IMAGE_BYTES + 1))).toBe(IMAGE_MESSAGE);
    expect(validateImage(imageFile("image/svg+xml", 1))).toBe(IMAGE_MESSAGE);
  });
});
