// コメント1件の表示（docs/screens.md「2.4」）。自分のコメントにだけ「削除」を出す。
// 本文は文字として出す（HTML として解釈しない）。アイコン・表示名・ユーザー名を押すと、コメントした人のプロフィール（S5）へ移る
import { Box, Button, Stack, Typography } from "@mui/material";
import { fullDateTime, relativeTime } from "../format";
import type { Comment } from "../types";
import { AvatarLink, NameLink } from "./UserLinks";

interface Props {
  comment: Comment;
  onDelete: (comment: Comment) => void;
  deleting: boolean;
}

export function CommentItem({ comment, onDelete, deleting }: Props) {
  const { author } = comment;
  return (
    <Box component="li" sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider" }}>
      <AvatarLink user={author} />
      <Box sx={{ minWidth: 0, flex: 1 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: "flex-start" }}>
          <Typography
            component="div"
            variant="body2"
            color="text.secondary"
            sx={{ overflowWrap: "anywhere", flex: 1, minWidth: 0 }}
          >
            <NameLink user={author} />
            {" ・ "}
            <time dateTime={comment.createdAt} title={fullDateTime(comment.createdAt)}>
              {relativeTime(comment.createdAt)}
            </time>
          </Typography>
          {comment.mine && (
            <Button size="small" variant="outlined" color="error" onClick={() => onDelete(comment)} disabled={deleting}>
              削除
            </Button>
          )}
        </Stack>
        <Typography component="div" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere", mt: 0.5 }}>
          {comment.body}
        </Typography>
      </Box>
    </Box>
  );
}
