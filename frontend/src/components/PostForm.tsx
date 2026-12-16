// S3 の投稿フォーム（docs/screens.md「2.3」、docs/features/f3-post.md「3.1」）。
// 文字数カウンターを出し、空（空白と改行だけも含む）のときと280文字を超えたときは「投稿」を押せない。
// 画像の添付（F4）は、その機能を作るときに足す
import { Alert, Box, Button, Stack, TextField, Typography } from "@mui/material";
import { useState, type FormEvent } from "react";
import { postsApi } from "../api/posts";
import { ApiError } from "../api/client";
import type { Me, Post } from "../types";
import { MAX_POST_LENGTH, charCount, isValidPostBody } from "../validation";
import { UserAvatar } from "./UserAvatar";

interface Props {
  me: Me;
  /** 投稿できたとき */
  onPosted: (post: Post) => void;
  /** ログインが切れていたとき（再発行もできなかった） */
  onUnauthorized: () => void;
}

export function PostForm({ me, onPosted, onUnauthorized }: Props) {
  const [body, setBody] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const count = charCount(body);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!isValidPostBody(body) || submitting) return;
    setError(null);
    // 送信中は押せなくする（二重に投稿されないようにする）
    setSubmitting(true);
    try {
      const post = await postsApi.create(body);
      setBody("");
      onPosted(post);
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) onUnauthorized();
      else setError(e instanceof ApiError ? e.message : "エラーが起きました");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Box
      component="form"
      noValidate
      onSubmit={submit}
      sx={{ display: "flex", gap: 1.5, p: 2, borderBottom: 1, borderColor: "divider" }}
    >
      <UserAvatar displayName={me.displayName} avatarUrl={me.avatarUrl} />
      <Stack spacing={1} sx={{ flex: 1, minWidth: 0 }}>
        {error && (
          <Alert severity="error" role="alert">
            {error}
          </Alert>
        )}
        <TextField
          placeholder="いまどうしてる？"
          multiline
          minRows={2}
          value={body}
          onChange={(e) => setBody(e.target.value)}
          fullWidth
          slotProps={{ htmlInput: { "aria-label": "投稿の本文", "aria-describedby": "post-count" } }}
        />
        <Stack direction="row" spacing={2} sx={{ alignItems: "center", justifyContent: "flex-end" }}>
          <Typography
            id="post-count"
            variant="body2"
            color={count > MAX_POST_LENGTH ? "error" : "text.secondary"}
          >
            {count}/{MAX_POST_LENGTH}
          </Typography>
          <Button type="submit" variant="contained" disabled={!isValidPostBody(body) || submitting}>
            投稿
          </Button>
        </Stack>
      </Stack>
    </Box>
  );
}
