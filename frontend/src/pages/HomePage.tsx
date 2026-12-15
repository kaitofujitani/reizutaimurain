// ログイン後の画面（/）。タイムライン（S3）を作るまでの仮の画面で、ログインできたことと、ログイン中のユーザーを表示する
import { Alert, AppBar, Box, Button, CircularProgress, Container, Toolbar, Typography } from "@mui/material";
import { useEffect, useState } from "react";
import { useNavigate } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { APP_NAME } from "../components/AuthLayout";
import type { Me } from "../types";

export function HomePage() {
  const navigate = useNavigate();
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState<string | null>(null);

  // ログインしているかを A4 で確かめる。ログインしていなければ（再発行もできなければ）ログイン画面へ移る
  useEffect(() => {
    authApi.me().then(setMe, (e: unknown) => {
      if (e instanceof ApiError && e.status === 401) navigate("/login", { replace: true });
      else setError(e instanceof ApiError ? e.message : "エラーが起きました");
    });
  }, [navigate]);

  const logout = async () => {
    try {
      await authApi.logout();
      navigate("/login", { replace: true });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : "エラーが起きました");
    }
  };

  return (
    <>
      <AppBar position="static" color="inherit" elevation={0} sx={{ borderBottom: 1, borderColor: "divider" }}>
        <Toolbar>
          <Typography component="div" variant="h6" sx={{ flexGrow: 1, fontWeight: 700, color: "primary.main" }}>
            {APP_NAME}
          </Typography>
          {me && <Button onClick={logout}>ログアウト</Button>}
        </Toolbar>
      </AppBar>
      <Container component="main" maxWidth="sm" sx={{ py: 6, textAlign: "center" }}>
        {error && <Alert severity="error">{error}</Alert>}
        {!me && !error && <CircularProgress aria-label="読み込み中" />}
        {me && (
          <Box>
            <Typography component="h1" variant="h4" sx={{ fontWeight: 700, mb: 2 }}>
              ログイン成功
            </Typography>
            <Typography>
              ようこそ、{me.displayName}（@{me.username}）さん
            </Typography>
          </Box>
        )}
      </Container>
    </>
  );
}
