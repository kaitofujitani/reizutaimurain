// S4 のコメントの入力欄（docs/screens.md「2.4」、docs/features/f5-comment.md「3.1」）。
// 文字数カウンターを出し、空（空白と改行だけも含む）のときと280文字を超えたときは「送信」を押せない。送信中も押せない
import { Alert, Box, Button, Stack, TextField, Typography } from "@mui/material";
import { useId, useState, type FormEvent } from "react";
import { ApiError } from "../api/client";
import { commentsApi } from "../api/comments";
import type { Comment, Me } from "../types";
import { MAX_POST_LENGTH, charCount, isValidPostBody } from "../validation";
import { UserAvatar } from "./UserAvatar";

interface Props {
  me: Me;
  postId: number;
  /** コメントできたとき */
  onCommented: (comment: Comment) => void;
  /** ログインが切れていたとき（再発行もできなかった） */
  onUnauthorized: () => void;
}

export function CommentForm({ me, postId, onCommented, onUnauthorized }: Props) {
  const [body, setBody] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const countId = useId();
  const count = charCount(body);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!isValidPostBody(body) || submitting) return;
    setError(null);
    setSubmitting(true);
    try {
      const comment = await commentsApi.create(postId, body);
      setBody("");
      onCommented(comment);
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
          placeholder="コメントを書く"
          multiline
          minRows={1}
          value={body}
          onChange={(e) => setBody(e.target.value)}
          fullWidth
          slotProps={{ htmlInput: { "aria-label": "コメントの本文", "aria-describedby": countId } }}
        />
        <Stack direction="row" spacing={2} sx={{ alignItems: "center", justifyContent: "flex-end" }}>
          <Typography id={countId} variant="body2" color={count > MAX_POST_LENGTH ? "error" : "text.secondary"}>
            {count}/{MAX_POST_LENGTH}
          </Typography>
          <Button type="submit" variant="contained" disabled={!isValidPostBody(body) || submitting}>
            送信
          </Button>
        </Stack>
      </Stack>
    </Box>
  );
}
