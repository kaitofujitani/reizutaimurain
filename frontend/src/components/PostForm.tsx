// S3 の投稿フォーム（docs/screens.md「2.3」、docs/features/f3-post.md「3.1」・f4-image.md「8.1」）。
// 文字数カウンターを出し、空（空白と改行だけも含む）のときと280文字を超えたときは「投稿」を押せない。
// 画像は4枚まで選べ、選んだ時点でプレビューを出して1枚ずつ外せる。4枚選んだら「画像」を押せなくする
import { Alert, Box, Button, IconButton, Stack, TextField, Typography } from "@mui/material";
import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from "react";
import { postsApi } from "../api/posts";
import { ApiError } from "../api/client";
import type { Me, Post } from "../types";
import { IMAGE_TYPES, MAX_IMAGES, MAX_POST_LENGTH, charCount, isValidPostBody, validateImage } from "../validation";
import { UserAvatar } from "./UserAvatar";

interface Props {
  me: Me;
  /** 投稿できたとき */
  onPosted: (post: Post) => void;
  /** ログインが切れていたとき（再発行もできなかった） */
  onUnauthorized: () => void;
}

/** 選んだ画像。url はプレビュー用にブラウザの中だけで使う URL（使い終わったら revokeObjectURL で手放す） */
interface Picked {
  file: File;
  url: string;
}

const release = (images: Picked[]) => images.forEach((image) => URL.revokeObjectURL(image.url));

export function PostForm({ me, onPosted, onUnauthorized }: Props) {
  const [body, setBody] = useState("");
  const [images, setImages] = useState<Picked[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const count = charCount(body);

  // 画面を離れたら、プレビュー用の URL を手放す
  const imagesRef = useRef(images);
  useEffect(() => {
    imagesRef.current = images;
  }, [images]);
  useEffect(() => () => release(imagesRef.current), []);

  const pick = (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? []);
    // 同じファイルをもう一度選んでも change が起きるように空にする
    event.target.value = "";
    let message: string | null = null;
    const added: Picked[] = [];
    for (const file of files) {
      if (images.length + added.length >= MAX_IMAGES) {
        message = "画像は4枚まで付けられます";
        break;
      }
      const invalid = validateImage(file);
      if (invalid) message = invalid;
      else added.push({ file, url: URL.createObjectURL(file) });
    }
    setError(message);
    setImages([...images, ...added]);
  };

  const remove = (index: number) => {
    release([images[index]]);
    setImages(images.filter((_, i) => i !== index));
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!isValidPostBody(body) || submitting) return;
    setError(null);
    // 送信中は押せなくする（二重に投稿されないようにする）
    setSubmitting(true);
    try {
      const post = await postsApi.create(
        body,
        images.map((image) => image.file),
      );
      setBody("");
      release(images);
      setImages([]);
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
        {images.length > 0 && (
          <Box component="ul" aria-label="選んだ画像" sx={{ display: "flex", flexWrap: "wrap", gap: 1, m: 0, p: 0, listStyle: "none" }}>
            {images.map((image, index) => (
              <Box component="li" key={image.url} sx={{ position: "relative" }}>
                <Box
                  component="img"
                  src={image.url}
                  alt={`選んだ画像 ${index + 1}`}
                  sx={{ display: "block", width: 96, height: 96, objectFit: "cover", borderRadius: 2, border: 1, borderColor: "divider" }}
                />
                <IconButton
                  size="small"
                  aria-label={`画像 ${index + 1} を外す`}
                  onClick={() => remove(index)}
                  // 送っているあいだは外せない（送る画像は押した時点で決まっているため）
                  disabled={submitting}
                  sx={{
                    position: "absolute",
                    top: 4,
                    right: 4,
                    width: 26,
                    height: 26,
                    bgcolor: "rgba(0, 0, 0, 0.6)",
                    color: "common.white",
                    "&:hover": { bgcolor: "rgba(0, 0, 0, 0.8)" },
                    "&.Mui-disabled": { bgcolor: "rgba(0, 0, 0, 0.4)", color: "rgba(255, 255, 255, 0.6)" },
                  }}
                >
                  ×
                </IconButton>
              </Box>
            ))}
          </Box>
        )}
        <Stack direction="row" spacing={2} sx={{ alignItems: "center" }}>
          <Button
            type="button"
            onClick={() => fileInput.current?.click()}
            disabled={images.length >= MAX_IMAGES || submitting}
          >
            <span aria-hidden>🖼</span>
            &nbsp;画像
          </Button>
          <input
            ref={fileInput}
            type="file"
            accept={IMAGE_TYPES.join(",")}
            multiple
            hidden
            aria-label="画像を選ぶ"
            onChange={pick}
          />
          <Box sx={{ flex: 1 }} />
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
