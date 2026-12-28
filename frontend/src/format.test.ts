// 表示の形のテスト（docs/screens.md「共通：投稿の表示」）
import { describe, expect, it } from "vitest";
import { relativeTime } from "./format";

describe("投稿日時の表示", () => {
  const now = new Date("2026-12-16T12:00:00+09:00");
  const before = (seconds: number) => new Date(now.getTime() - seconds * 1000).toISOString();

  it("1分未満は「たった今」、1時間未満は「n分前」、1日未満は「n時間前」", () => {
    expect(relativeTime(before(30), now)).toBe("たった今");
    expect(relativeTime(before(5 * 60), now)).toBe("5分前");
    expect(relativeTime(before(3 * 3600), now)).toBe("3時間前");
  });

  it.each([
    [59, "たった今"],
    [60, "1分前"],
    [59 * 60 + 59, "59分前"],
    [60 * 60, "1時間前"],
    [24 * 60 * 60 - 1, "23時間前"],
    [24 * 60 * 60, "12月15日"],
  ])("境目の %i 秒前は「%s」", (seconds, expected) => {
    expect(relativeTime(before(seconds), now)).toBe(expected);
  });

  it("1日以上前は日付、去年以前は年も出す", () => {
    expect(relativeTime("2026-12-11T10:00:00+09:00", now)).toBe("12月11日");
    expect(relativeTime("2025-12-11T10:00:00+09:00", now)).toBe("2025年12月11日");
  });
});
