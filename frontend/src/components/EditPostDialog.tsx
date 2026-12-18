// 投稿の編集のモーダル（docs/screens.md「2.4」、docs/features/f3-post.md「3.3」）。
// 今の本文が入った状態で開き、文字数カウンターと「キャンセル」「保存」を出す。編集できるのは本文だけ。
// 「キャンセル」か Esc で、変更を捨てて閉じる。本文を変えずに「保存」したときは、何も送らずに閉じる（「編集済み」にしない）。
// 開くたびに今の本文から始めるため、呼ぶ側は開いているあいだだけ描画する
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
  Typography,
} from "@mui/material";
import { useId, useState, type FormEvent } from "react";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import type { Post } from "../types";
import { MAX_POST_LENGTH, charCount, isValidPostBody } from "../validation";

interface Props {
  post: Post;
  onClose: () => void;
  /** 保存できたとき（変えたあとの投稿） */
  onSaved: (post: Post) => void;
  /** ログインが切れていたとき（再発行もできなかった） */
  onUnauthorized: () => void;
}

export function EditPostDialog({ post, onClose, onSaved, onUnauthorized }: Props) {
  const [body, setBody] = useState(post.body);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const titleId = useId();
  const countId = useId();
  const count = charCount(body);

  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (!isValidPostBody(body) || saving) return;
    if (body === post.body) {
      onClose();
      return;
    }
    setError(null);
    setSaving(true);
    try {
      onSaved(await postsApi.update(post.id, body));
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) onUnauthorized();
      else setError(e instanceof ApiError ? e.message : "エラーが起きました");
      setSaving(false);
    }
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      {/* 「保存」を送信ボタンにするため、中身を form で包む */}
      <Box component="form" noValidate onSubmit={save}>
        <DialogTitle id={titleId}>投稿を編集</DialogTitle>
        <DialogContent>
          {error && (
            <Alert severity="error" role="alert" sx={{ mb: 2 }}>
              {error}
            </Alert>
          )}
          <TextField
            multiline
            minRows={3}
            value={body}
            onChange={(e) => setBody(e.target.value)}
            fullWidth
            sx={{ mt: 1 }}
            slotProps={{ htmlInput: { "aria-label": "投稿の本文", "aria-describedby": countId } }}
          />
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
            編集できるのは本文だけです。画像は変えられません
          </Typography>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Typography
            id={countId}
            variant="body2"
            color={count > MAX_POST_LENGTH ? "error" : "text.secondary"}
            sx={{ mr: "auto" }}
          >
            {count}/{MAX_POST_LENGTH}
          </Typography>
          <Button onClick={onClose}>キャンセル</Button>
          <Button type="submit" variant="contained" disabled={!isValidPostBody(body) || saving}>
            保存
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}
