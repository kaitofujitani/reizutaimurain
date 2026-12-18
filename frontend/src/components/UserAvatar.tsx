// ユーザーのアイコン。未設定（avatarUrl が null）のときは、表示名の頭文字を丸の中に出す（docs/features/f7-profile.md「5. 決まりごと」）
import { Avatar } from "@mui/material";

const segmenter = new Intl.Segmenter("ja", { granularity: "grapheme" });

interface Props {
  displayName: string;
  avatarUrl: string | null;
  /** 大きさ（px）。プロフィールでは大きく出す */
  size?: number;
}

export function UserAvatar({ displayName, avatarUrl, size = 40 }: Props) {
  // 絵文字などでも崩れないよう、見た目の1文字を取り出す
  const initial = segmenter.segment(displayName)[Symbol.iterator]().next().value?.segment ?? "?";
  return (
    // 名前は横に文字で出すので、読み上げでは飛ばす
    <Avatar src={avatarUrl ?? undefined} alt="" aria-hidden sx={{ width: size, height: size, fontSize: size / 2 }}>
      {initial}
    </Avatar>
  );
}
