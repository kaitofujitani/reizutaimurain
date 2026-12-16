// 入力のルールのテスト（docs/features/f1-auth.md・f3-post.md「4. 入力のルール」）
import { describe, expect, it } from "vitest";
import {
  charCount,
  isValidPostBody,
  validateDisplayName,
  validateEmail,
  validatePassword,
  validateUsername,
} from "./validation";

describe("入力のルール", () => {
  it("文字数は見た目の1文字で数える", () => {
    expect(charCount("あいう")).toBe(3);
    expect(charCount("👨‍👩‍👧")).toBe(1);
  });

  it("ユーザー名は英数字と _ の3〜15文字", () => {
    expect(validateUsername("ab_1")).toBeNull();
    expect(validateUsername("ab")).not.toBeNull();
    expect(validateUsername("a".repeat(16))).not.toBeNull();
    expect(validateUsername("やまだ")).not.toBeNull();
  });

  it("表示名は前後の空白を除いて1〜50文字", () => {
    expect(validateDisplayName("  山田  ")).toBeNull();
    expect(validateDisplayName("   ")).toBe("1〜50文字で入力してください");
    expect(validateDisplayName("👍".repeat(50))).toBeNull();
    expect(validateDisplayName("a".repeat(51))).not.toBeNull();
  });

  it("メールアドレスの形", () => {
    expect(validateEmail("yamada@example.com")).toBeNull();
    expect(validateEmail("yamada@example")).not.toBeNull();
  });

  it("パスワードは8文字以上、72バイト以下", () => {
    expect(validatePassword("1234567")).toBe("8文字以上で入力してください");
    expect(validatePassword("a".repeat(72))).toBeNull();
    expect(validatePassword("a".repeat(73))).toBe("長すぎます（半角72文字まで）");
    // 全角は1文字3バイト
    expect(validatePassword("あ".repeat(25))).toBe("長すぎます（半角72文字まで）");
  });

  it("投稿の本文は1〜280文字で、空白と改行だけは空として扱う", () => {
    expect(isValidPostBody("こんにちは")).toBe(true);
    expect(isValidPostBody("  前後の空白も数える  ")).toBe(true);
    expect(isValidPostBody("")).toBe(false);
    expect(isValidPostBody(" \n\n　")).toBe(false);
    expect(isValidPostBody("あ".repeat(280))).toBe(true);
    expect(isValidPostBody("あ".repeat(281))).toBe(false);
    expect(isValidPostBody("👨‍👩‍👧".repeat(280))).toBe(true);
  });
});
