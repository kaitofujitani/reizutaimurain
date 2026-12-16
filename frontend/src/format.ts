// 表示の形をそろえる（docs/screens.md「共通：投稿の表示」）

/**
 * 投稿日時を「5分前」「3時間前」のように出す。1日以上前は「12月11日」、去年以前は「2025年12月11日」。
 * 1分未満は「たった今」
 */
export function relativeTime(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  const seconds = (now.getTime() - date.getTime()) / 1000;
  if (seconds < 60) return "たった今";
  if (seconds < 3600) return `${Math.floor(seconds / 60)}分前`;
  if (seconds < 86400) return `${Math.floor(seconds / 3600)}時間前`;
  const year = date.getFullYear() === now.getFullYear() ? "" : `${date.getFullYear()}年`;
  return `${year}${date.getMonth() + 1}月${date.getDate()}日`;
}

const pad = (n: number) => String(n).padStart(2, "0");

/** 「2026/12/11 10:00」の形（マウスを乗せたときの正確な日時） */
export function fullDateTime(iso: string): string {
  const d = new Date(iso);
  return `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
