// S4 投稿詳細画面（docs/screens.md「2.4」、docs/features/f3-post.md「3.2」「3.3」・f5-comment.md）。
// 1件の投稿を出し、自分の投稿にだけ「編集」「削除」を出す。削除したらタイムライン（S3）へ戻る。
// 投稿がなければ（削除された投稿の URL を開いたら）「この投稿は削除されました」と出す。
// その下にコメントの入力欄と、コメントの一覧（古い順に20件ずつ「もっと見る」）を出す
import { Alert, Box, Button, CircularProgress, Container, Stack } from "@mui/material";
import { useCallback, useEffect, useState } from "react";
import { useLocation, useNavigate, useParams } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { commentsApi } from "../api/comments";
import { postsApi } from "../api/posts";
import { AppHeader } from "../components/AppHeader";
import { CommentForm } from "../components/CommentForm";
import { CommentItem } from "../components/CommentItem";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { EditPostDialog } from "../components/EditPostDialog";
import { PostCard } from "../components/PostCard";
import { VisuallyHidden } from "../components/VisuallyHidden";
import type { Comment, Me, Post } from "../types";

const DELETED_MESSAGE = "この投稿は削除されました";
const ERROR_MESSAGE = "エラーが起きました";

/** 読み込んだ結果。どの投稿の結果かも持ち、URL の投稿と違えば（移った直後は）読み込み中として扱う */
interface Loaded {
  id: string;
  post: Post | null;
  error: string | null;
}

/** 読み込んだコメント。Loaded と同じく、どの投稿の結果かを持つ */
interface LoadedComments {
  id: string;
  items: Comment[];
  nextCursor: string | null;
}

export function PostDetailPage() {
  const { id = "" } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  // 数字でない id は、問い合わせずに「削除されました」と出す
  const validId = /^\d+$/.test(id);

  const [me, setMe] = useState<Me | null>(null);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadedComments, setLoadedComments] = useState<LoadedComments | null>(null);
  const [editing, setEditing] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [deletingCommentId, setDeletingCommentId] = useState<number | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  // 削除の確認画面で確かめているもの（投稿か、どのコメントか）。null なら閉じている
  const [confirming, setConfirming] = useState<{ kind: "post" } | { kind: "comment"; comment: Comment } | null>(null);

  const current = loaded?.id === id ? loaded : null;
  const post = current?.post ?? null;
  const error = validId ? (current?.error ?? null) : DELETED_MESSAGE;
  const comments = loadedComments?.id === id ? loadedComments : null;

  const toLogin = useCallback(() => navigate("/login", { replace: true }), [navigate]);

  /** 操作の失敗を出す。ログインが切れていれば（再発行もできなければ）ログイン画面へ移る */
  const handleActionError = (e: unknown) => {
    if (e instanceof ApiError && e.status === 401) toLogin();
    else setActionError(e instanceof ApiError ? e.message : ERROR_MESSAGE);
  };

  // コメントの入力欄のアイコンに使う
  useEffect(() => {
    authApi.me().then(setMe, (e: unknown) => e instanceof ApiError && e.status === 401 && toLogin());
  }, [toLogin]);

  // 投稿（A7）とコメント（A10）を読み込む。途中でほかの投稿に移ったら、前の結果は使わない
  useEffect(() => {
    if (!validId) return;
    let active = true;
    const onError = (e: unknown) => {
      if (!active) return;
      if (e instanceof ApiError && e.status === 401) toLogin();
      else setLoaded({ id, post: null, error: e instanceof ApiError ? e.message : ERROR_MESSAGE });
    };
    postsApi.get(Number(id)).then((p) => active && setLoaded({ id, post: p, error: null }), onError);
    commentsApi.list(Number(id)).then(
      (page) => active && setLoadedComments({ id, items: page.items, nextCursor: page.nextCursor }),
      // 投稿がないときの表示は A7 の結果で出す
      () => undefined,
    );
    return () => {
      active = false;
    };
  }, [id, validId, toLogin]);

  // この画面から開いた（アプリの中から移ってきた）なら前の画面へ、URL を直接開いたならタイムラインへ戻る
  const back = () => (location.key === "default" ? navigate("/") : navigate(-1));

  // 確認画面で「削除」を押したあとに呼ぶ
  const remove = async () => {
    if (!post) return;
    setActionError(null);
    setDeleting(true);
    try {
      await postsApi.remove(post.id);
      navigate("/", { replace: true });
    } catch (e) {
      handleActionError(e);
      setDeleting(false);
    }
  };

  const saved = (p: Post) => {
    setLoaded({ id, post: p, error: null });
    setEditing(false);
  };

  /** 投稿のコメント数を変える（コメントの作成・削除のあと） */
  const addCommentCount = (diff: number) =>
    setLoaded((prev) =>
      prev?.post ? { ...prev, post: { ...prev.post, commentCount: prev.post.commentCount + diff } } : prev,
    );

  // 古い順の一番下に足す。続きをまだ読んでいなければ、続きを読んだときに同じものを出さないようにする（loadMore）
  const addComment = (comment: Comment) => {
    setLoadedComments((prev) => prev && { ...prev, items: [...prev.items, comment] });
    addCommentCount(1);
  };

  const loadMore = async () => {
    if (!comments?.nextCursor || !post) return;
    setLoadingMore(true);
    try {
      const page = await commentsApi.list(post.id, comments.nextCursor);
      setLoadedComments((prev) => {
        if (prev?.id !== id) return prev;
        const known = new Set(prev.items.map((c) => c.id));
        return { id, items: [...prev.items, ...page.items.filter((c) => !known.has(c.id))], nextCursor: page.nextCursor };
      });
    } catch (e) {
      handleActionError(e);
    } finally {
      setLoadingMore(false);
    }
  };

  // 確認画面で「削除」を押したあとに呼ぶ
  const removeComment = async (comment: Comment) => {
    setActionError(null);
    setDeletingCommentId(comment.id);
    try {
      await commentsApi.remove(comment.id);
      setLoadedComments((prev) => prev && { ...prev, items: prev.items.filter((c) => c.id !== comment.id) });
      addCommentCount(-1);
    } catch (e) {
      handleActionError(e);
    } finally {
      setDeletingCommentId(null);
    }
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
          <>
            <PostCard
              post={post}
              detail
              actions={
                post.mine && (
                  <Stack direction="row" spacing={1}>
                    <Button size="small" variant="outlined" onClick={() => setEditing(true)}>
                      編集
                    </Button>
                    <Button size="small" variant="outlined" color="error" onClick={() => setConfirming({ kind: "post" })} disabled={deleting}>
                      削除
                    </Button>
                  </Stack>
                )
              }
            />
            <VisuallyHidden component="h2">コメント</VisuallyHidden>
            {me && <CommentForm me={me} postId={post.id} onCommented={addComment} onUnauthorized={toLogin} />}
            {comments && (
              <Box component="ul" aria-label="コメント" sx={{ listStyle: "none", m: 0, p: 0 }}>
                {comments.items.map((c) => (
                  <CommentItem key={c.id} comment={c} onDelete={(comment) => setConfirming({ kind: "comment", comment })} deleting={deletingCommentId === c.id} />
                ))}
              </Box>
            )}
            {comments?.nextCursor && (
              <Box sx={{ display: "grid", placeItems: "center", p: 2 }}>
                <Button variant="outlined" onClick={loadMore} disabled={loadingMore}>
                  もっと見る
                </Button>
              </Box>
            )}
          </>
        )}
        {editing && post && (
          <EditPostDialog post={post} onClose={() => setEditing(false)} onSaved={saved} onUnauthorized={toLogin} />
        )}
        <ConfirmDialog
          open={confirming !== null}
          message={confirming?.kind === "comment" ? "このコメントを削除しますか？" : "この投稿を削除しますか？"}
          confirmLabel="削除"
          onCancel={() => setConfirming(null)}
          onConfirm={() => {
            if (confirming?.kind === "comment") void removeComment(confirming.comment);
            else void remove();
            setConfirming(null);
          }}
        />
      </Container>
    </>
  );
}
