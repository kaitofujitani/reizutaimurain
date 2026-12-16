// ログインが必要な画面（S3〜S8）の共通のヘッダー（docs/screens.md「共通：ヘッダー」）。
// ユーザー検索（🔍・S8）と自分のアイコン（S5）は、その画面を作るときに足す
import { AppBar, Button, Link, Toolbar } from "@mui/material";
import { useState } from "react";
import { Link as RouterLink, useNavigate } from "react-router";
import { authApi } from "../api/auth";
import { APP_NAME } from "./AuthLayout";

export function AppHeader() {
  const navigate = useNavigate();
  const [loggingOut, setLoggingOut] = useState(false);

  // ログアウトに失敗しても（通信の失敗など）、ログイン画面へ移る。サーバー側のトークンは期限で使えなくなる
  const logout = async () => {
    setLoggingOut(true);
    await authApi.logout().catch(() => undefined);
    navigate("/login", { replace: true });
  };

  return (
    <AppBar position="sticky" color="inherit" elevation={0} sx={{ borderBottom: 1, borderColor: "divider" }}>
      <Toolbar>
        <Link
          component={RouterLink}
          to="/"
          underline="none"
          variant="h6"
          sx={{ flexGrow: 1, fontWeight: 700, color: "primary.main" }}
        >
          {APP_NAME}
        </Link>
        <Button onClick={logout} disabled={loggingOut}>
          ログアウト
        </Button>
      </Toolbar>
    </AppBar>
  );
}
