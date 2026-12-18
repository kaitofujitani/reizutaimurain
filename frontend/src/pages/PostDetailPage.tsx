// S4 投稿詳細画面（docs/screens.md「2.4」、docs/features/f3-post.md「3.2」「3.3」）。
// 1件の投稿を出し、自分の投稿にだけ「編集」「削除」を出す。削除したらタイムライン（S3）へ戻る。
// 投稿がなければ（削除された投稿の URL を開いたら）「この投稿は削除されました」と出す。
// コメント（F5）は、その機能を作るときに足す
import { Alert, Box, Button, CircularProgress, Container, Stack } from "@mui/material";
import { useCallback, useEffect, useState } from "react";
import { useLocation, useNavigate, useParams } from "react-router";
import { ApiError } from "../api/client";
import { postsApi } from "../api/posts";
import { AppHeader } from "../components/AppHeader";
import { EditPostDialog } from "../components/EditPostDialog";
import { PostCard } from "../components/PostCard";
import { VisuallyHidden } from "../components/VisuallyHidden";
import type { Post } from "../types";

const DELETED_MESSAGE = "この投稿は削除されました";
const ERROR_MESSAGE = "エラーが起きました";

/** 読み込んだ結果。どの投稿の結果かも持ち、URL の投稿と違えば（移った直後は）読み込み中として扱う */
interface Loaded {
  id: string;
  post: Post | null;
  error: string | null;
}

export function PostDetailPage() {
  const { id = "" } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  // 数字でない id は、問い合わせずに「削除されました」と出す
  const validId = /^\d+$/.test(id);

  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [editing, setEditing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);

  const current = loaded?.id === id ? loaded : null;
  const post = current?.post ?? null;
  const error = validId ? (current?.error ?? null) : DELETED_MESSAGE;

  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  useEffect(() => {
    if (!validId) return;
    let active = true;
    postsApi.get(Number(id)).then(
      (p) => active && setLoaded({ id, post: p, error: null }),
      (e: unknown) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 401) toLogin();
        else setLoaded({ id, post: null, error: e instanceof ApiError ? e.message : ERROR_MESSAGE });
      },
    );
    return () => {
      active = false;
    };
  }, [id, validId, toLogin]);

  // この画面から開いた（アプリの中から移ってきた）なら前の画面へ、URL を直接開いたならタイムラインへ戻る
  const back = () => (location.key === "default" ? navigate("/") : navigate(-1));

  const remove = async () => {
    if (!post || !window.confirm("この投稿を削除しますか？")) return;
    setActionError(null);
    setDeleting(true);
    try {
      await postsApi.remove(post.id);
      navigate("/", { replace: true });
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) toLogin();
      else setActionError(e instanceof ApiError ? e.message : ERROR_MESSAGE);
      setDeleting(false);
    }
  };

  const saved = (p: Post) => {
    setLoaded({ id, post: p, error: null });
    setEditing(false);
  };

  return (
    <>
      <AppHeader />
      <Container component="main" maxWidth="sm" disableGutters sx={{ borderLeft: 1, borderRight: 1, borderColor: "divider", minHeight: "100vh" }}>
        <VisuallyHidden component="h1">投稿</VisuallyHidden>
        <Box sx={{ px: 1, py: 0.5, borderBottom: 1, borderColor: "divider" }}>
          <Button onClick={back}>← 戻る</Button>
        </Box>
        {error && (
          <Alert severity={error === DELETED_MESSAGE ? "info" : "error"} role="alert" sx={{ m: 2 }}>
            {error}
          </Alert>
        )}
        {!error && !post && (
          <Box sx={{ display: "grid", placeItems: "center", p: 4 }}>
            <CircularProgress aria-label="読み込み中" />
          </Box>
        )}
        {actionError && (
          <Alert severity="error" role="alert" sx={{ m: 2 }}>
            {actionError}
          </Alert>
        )}
        {post && (
          <PostCard
            post={post}
            detail
            actions={
              post.mine && (
                <Stack direction="row" spacing={1}>
                  <Button size="small" variant="outlined" onClick={() => setEditing(true)}>
                    編集
                  </Button>
                  <Button size="small" variant="outlined" color="error" onClick={remove} disabled={deleting}>
                    削除
                  </Button>
                </Stack>
              )
            }
          />
        )}
        {editing && post && (
          <EditPostDialog post={post} onClose={() => setEditing(false)} onSaved={saved} onUnauthorized={toLogin} />
        )}
      </Container>
    </>
  );
}
