// 削除などの前の確認画面（docs/screens.md「2.4」）。ブラウザ標準の window.confirm は使わず、見本（mock の confirm-dialog）と同じく
// 確かめる文言と「キャンセル」「削除」などのボタンを出す。「キャンセル」・Esc・外側を押すと、何もせずに閉じる。
// 開いたときは「キャンセル」を選んだ状態にする（Enter を続けて押しても消えないようにする）
import { Button, Dialog, DialogActions, DialogContent, DialogContentText } from "@mui/material";
import { useId, useRef } from "react";

interface Props {
  open: boolean;
  /** 確かめる文言（例：「この投稿を削除しますか？」）。確認画面の名前としても読み上げる */
  message: string;
  /** 実行するボタンの文字（例：「削除」） */
  confirmLabel: string;
  onConfirm: () => void;
  onCancel: () => void;
}

export function ConfirmDialog({ open, message, confirmLabel, onConfirm, onCancel }: Props) {
  const messageId = useId();
  const cancelRef = useRef<HTMLButtonElement>(null);
  return (
    <Dialog
      open={open}
      onClose={onCancel}
      aria-labelledby={messageId}
      maxWidth="xs"
      fullWidth
      // 開ききったら「キャンセル」を選ぶ（autoFocus 属性は使わない）
      slotProps={{ transition: { onEntered: () => cancelRef.current?.focus() } }}
    >
      <DialogContent>
        <DialogContentText id={messageId} sx={{ color: "text.primary" }}>
          {message}
        </DialogContentText>
      </DialogContent>
      <DialogActions>
        <Button ref={cancelRef} onClick={onCancel}>
          キャンセル
        </Button>
        <Button variant="contained" color="error" onClick={onConfirm}>
          {confirmLabel}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
