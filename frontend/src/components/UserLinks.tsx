// プロフィール（S5）へのリンク（docs/screens.md「共通：投稿の表示」）。
// 投稿・コメント・ユーザーの一覧で、アイコン・表示名・ユーザー名のどれを押してもその人のプロフィールへ移る
import { Box, Link } from "@mui/material";
import { Link as RouterLink } from "react-router";
import { profilePath } from "../paths";
import type { Author } from "../types";
import { UserAvatar } from "./UserAvatar";

/** アイコンのリンク。名前のリンクと行き先が同じなので、Tab では選ばず読み上げもしない */
export function AvatarLink({ user }: { user: Author }) {
  return (
    <Link component={RouterLink} to={profilePath(user.username)} tabIndex={-1} aria-hidden underline="none" sx={{ alignSelf: "flex-start" }}>
      <UserAvatar displayName={user.displayName} avatarUrl={user.avatarUrl} />
    </Link>
  );
}

/** 「山田 太郎 @yamada」のリンク */
export function NameLink({ user }: { user: Author }) {
  return (
    <Link component={RouterLink} to={profilePath(user.username)} color="inherit" underline="hover">
      <Box component="span" sx={{ fontWeight: 700, color: "text.primary" }}>
        {user.displayName}
      </Box>{" "}
      @{user.username}
    </Link>
  );
}
