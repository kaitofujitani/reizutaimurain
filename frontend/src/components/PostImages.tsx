// 投稿の画像の表示（docs/features/f4-image.md「5. 表示の決まり」）。
// 選んだ順に、1枚は大きく1枚、2枚は横に2つ、3〜4枚は2×2 のマスに並べる。
// 画像を押すと大きく表示する（F4-3）。画像の URL は期限付きの署名付き URL で、サーバーが毎回作る
import { Box, Button, ButtonBase, Dialog, DialogActions, DialogContent } from "@mui/material";
import { useState } from "react";
import type { Post } from "../types";

interface Props {
  images: Post["images"];
}

export function PostImages({ images }: Props) {
  // 拡大している画像の番号（0 から）。null なら閉じている
  const [opened, setOpened] = useState<number | null>(null);
  if (images.length === 0) return null;

  const total = images.length;
  const alt = (index: number) => `投稿の画像 ${index + 1}/${total}`;
  const close = () => setOpened(null);

  return (
    <>
      <Box
        sx={{
          display: "grid",
          gridTemplateColumns: total === 1 ? "1fr" : "1fr 1fr",
          gap: 0.5,
          mt: 1,
          borderRadius: 3,
          overflow: "hidden",
        }}
      >
        {images.map((image, index) => (
          <ButtonBase key={image.position} aria-label={`${alt(index)}を拡大する`} onClick={() => setOpened(index)}>
            <Box
              component="img"
              src={image.url}
              alt={alt(index)}
              sx={{
                display: "block",
                width: "100%",
                objectFit: "cover",
                aspectRatio: total === 1 ? "16 / 9" : "4 / 3",
              }}
            />
          </ButtonBase>
        ))}
      </Box>
      <Dialog
        open={opened !== null}
        onClose={close}
        maxWidth="md"
        // 読み上げ用の名前は、role="dialog" が付く要素（paper）に付ける
        slotProps={{ paper: { "aria-label": opened === null ? undefined : alt(opened) } }}
      >
        {opened !== null && (
          <DialogContent>
            <Box
              component="img"
              src={images[opened].url}
              alt={alt(opened)}
              sx={{ display: "block", maxWidth: "100%", maxHeight: "75vh", mx: "auto" }}
            />
          </DialogContent>
        )}
        <DialogActions>
          <Button onClick={close}>閉じる</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
