// 投稿1件の表示（docs/screens.md「共通：投稿の表示」「2.4」）。タイムライン・投稿詳細・プロフィールで使う。
// 表示するのはコメント数といいね数だけで、インプレッション数とリツイートは出さない。
// 本文は文字として出す（React が HTML として解釈しないようにする）。
// 一覧では本文を押すと投稿詳細（S4）へ移る。詳細（detail）では正確な日時と「編集」「削除」などのボタン（actions）を出す。
// 画像は本文の下に出す（PostImages。押すと拡大する）。
// ♡ を押すと、ページを移動せずにいいね／取り消しが切り替わる（LikeButton）。
// アイコン・表示名・ユーザー名を押すと、その人のプロフィール（S5）へ移る
import { Box, Link, Stack, Typography } from "@mui/material";
import type { ReactNode } from "react";
import { Link as RouterLink } from "react-router";
import { fullDateTime, relativeTime } from "../format";
import type { Post } from "../types";
import { LikeButton } from "./LikeButton";
import { PostImages } from "./PostImages";
import { AvatarLink, NameLink } from "./UserLinks";
import { VisuallyHidden } from "./VisuallyHidden";

interface Props {
  post: Post;
  /** 投稿詳細（S4）での表示。本文はリンクにせず、日時を「2026/12/11 10:00」の形で本文の下に出す */
  detail?: boolean;
  /** 名前の行の右に出すボタン（S4 の「編集」「削除」） */
  actions?: ReactNode;
}

export function PostCard({ post, detail = false, actions }: Props) {
  const { author } = post;
  const edited = post.editedAt && "（編集済み）";
  const body = (
    <Typography component="div" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere", mt: 0.5 }}>
      {post.body}
    </Typography>
  );

  return (
    <Box component="article" sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider" }}>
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
            {!detail && (
              <>
                {" ・ "}
                <time dateTime={post.createdAt} title={fullDateTime(post.createdAt)}>
                  {relativeTime(post.createdAt)}
                </time>
                {edited}
              </>
            )}
          </Typography>
          {actions}
        </Stack>
        {detail ? (
          body
        ) : (
          // 本文を押すと投稿詳細（S4）へ移る
          <Link component={RouterLink} to={`/posts/${post.id}`} color="inherit" underline="none" sx={{ display: "block" }}>
            {body}
          </Link>
        )}
        {/* 画像はボタン（押すと拡大）なので、本文のリンクの外に置く（リンクの中にボタンを入れない） */}
        <PostImages images={post.images} />
        {detail && (
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
            <time dateTime={post.createdAt}>{fullDateTime(post.createdAt)}</time>
            {edited}
          </Typography>
        )}
        <Stack direction="row" spacing={3} sx={{ mt: 1, color: "text.secondary", alignItems: "center" }}>
          {/* 見た目は記号と数字、読み上げは「コメント 3件」のように文字で読ませる */}
          <Typography variant="body2">
            <span aria-hidden>💬 {post.commentCount}</span>
            <VisuallyHidden>コメント {post.commentCount}件</VisuallyHidden>
          </Typography>
          <LikeButton post={post} />
        </Stack>
      </Box>
    </Box>
  );
}
