// S2 ログイン画面（docs/screens.md「2.2」、docs/features/f1-auth.md「3.2」）
import { Alert, Box, Button, Link, Stack, TextField } from "@mui/material";
import { useEffect, useState, type FormEvent } from "react";
import { Link as RouterLink, useNavigate } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { AuthLayout } from "../components/AuthLayout";

export function LoginPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  // 開いたときに A4 を呼び、CSRF 対策のトークンを受け取る。ログイン済みならログイン後の画面へ移る
  useEffect(() => {
    authApi.me().then(
      () => navigate("/", { replace: true }),
      () => undefined,
    );
  }, [navigate]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await authApi.login({ email, password });
      navigate("/", { replace: true });
    } catch (e) {
      // 401 のときはサーバーの文言（メールアドレスまたはパスワードが違います）をそのまま出す。どちらが違うかは教えない
      setError(e instanceof ApiError ? e.message : "エラーが起きました");
      setSubmitting(false);
    }
  };

  return (
    <AuthLayout>
      <Box component="form" noValidate onSubmit={submit}>
        <Stack spacing={2}>
          {error && (
            <Alert severity="error" role="alert">
              {error}
            </Alert>
          )}
          <TextField
            id="email"
            label="メールアドレス"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            fullWidth
          />
          <TextField
            id="password"
            label="パスワード"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            fullWidth
          />
          <Button type="submit" variant="contained" size="large" fullWidth disabled={submitting}>
            ログイン
          </Button>
          <Link component={RouterLink} to="/signup" align="center">
            新規登録はこちら
          </Link>
        </Stack>
      </Box>
    </AuthLayout>
  );
}
