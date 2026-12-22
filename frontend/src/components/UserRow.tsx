// ユーザー一覧の1行（S7 フォロー・フォロワー一覧、S8 ユーザー検索）。
// アイコンと名前を押すとその人のプロフィール（S5）へ。自己紹介は1行目だけ出す。自分の行にはフォローボタンを出さない
import { Box, Typography } from "@mui/material";
import type { UserSummary } from "../types";
import { FollowButton } from "./FollowButton";
import { AvatarLink, NameLink } from "./UserLinks";

export function UserRow({ user }: { user: UserSummary }) {
  return (
    <Box component="li" sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider", alignItems: "flex-start" }}>
      <AvatarLink user={user} />
      <Box sx={{ minWidth: 0, flex: 1 }}>
        <Typography component="div" variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
          <NameLink user={user} />
        </Typography>
        {user.bio && (
          <Typography variant="body2" noWrap>
            {user.bio.split("\n")[0]}
          </Typography>
        )}
      </Box>
      {!user.me && <FollowButton username={user.username} followedByMe={user.followedByMe} />}
    </Box>
  );
}
