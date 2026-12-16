// ユーザーのアイコン。未設定（avatarUrl が null）のときは、表示名の頭文字を丸の中に出す（docs/features/f7-profile.md「5. 決まりごと」）
import { Avatar } from "@mui/material";

const segmenter = new Intl.Segmenter("ja", { granularity: "grapheme" });

interface Props {
  displayName: string;
  avatarUrl: string | null;
}

export function UserAvatar({ displayName, avatarUrl }: Props) {
  // 絵文字などでも崩れないよう、見た目の1文字を取り出す
  const initial = segmenter.segment(displayName)[Symbol.iterator]().next().value?.segment ?? "?";
  return (
    // 名前は横に文字で出すので、読み上げでは飛ばす
    <Avatar src={avatarUrl ?? undefined} alt="" aria-hidden sx={{ width: 40, height: 40 }}>
      {initial}
    </Avatar>
  );
}
