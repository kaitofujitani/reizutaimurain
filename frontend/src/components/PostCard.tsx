// 投稿1件の表示（docs/screens.md「共通：投稿の表示」）。タイムライン・投稿詳細・プロフィールで使う。
// 表示するのはコメント数といいね数だけで、インプレッション数とリツイートは出さない。
// 本文は文字として出す（React が HTML として解釈しないようにする）。
// いいねの操作（F6）・投稿詳細（S4）・プロフィール（S5）への移動は、その機能を作るときに足す
import { Box, Stack, Typography } from "@mui/material";
import { fullDateTime, relativeTime } from "../format";
import type { Post } from "../types";
import { UserAvatar } from "./UserAvatar";
import { VisuallyHidden } from "./VisuallyHidden";

export function PostCard({ post }: { post: Post }) {
  const { author } = post;
  return (
    <Box component="article" sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider" }}>
      <UserAvatar displayName={author.displayName} avatarUrl={author.avatarUrl} />
      <Box sx={{ minWidth: 0, flex: 1 }}>
        <Typography component="div" variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
          <Box component="span" sx={{ fontWeight: 700, color: "text.primary" }}>
            {author.displayName}
          </Box>{" "}
          @{author.username} ・{" "}
          <time dateTime={post.createdAt} title={fullDateTime(post.createdAt)}>
            {relativeTime(post.createdAt)}
          </time>
          {post.editedAt && "（編集済み）"}
        </Typography>
        <Typography sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere", mt: 0.5 }}>{post.body}</Typography>
        <Stack direction="row" spacing={3} sx={{ mt: 1, color: "text.secondary" }}>
          {/* 見た目は記号と数字、読み上げは「コメント 3件」のように文字で読ませる */}
          <Typography variant="body2">
            <span aria-hidden>💬 {post.commentCount}</span>
            <VisuallyHidden>コメント {post.commentCount}件</VisuallyHidden>
          </Typography>
          <Typography variant="body2" sx={{ color: post.likedByMe ? "error.main" : undefined }}>
            <span aria-hidden>
              {post.likedByMe ? "♥" : "♡"} {post.likeCount}
            </span>
            <VisuallyHidden>
              いいね {post.likeCount}件{post.likedByMe && "（いいね済み）"}
            </VisuallyHidden>
          </Typography>
        </Stack>
      </Box>
    </Box>
  );
}
