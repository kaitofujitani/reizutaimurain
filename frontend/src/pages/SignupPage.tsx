// S1 ユーザー登録画面（docs/screens.md「2.1」、docs/features/f1-auth.md「3.1」）
import { Alert, Box, Button, Link, Stack, TextField } from "@mui/material";
import { useEffect, useState, type FormEvent } from "react";
import { Link as RouterLink, useNavigate } from "react-router";
import { authApi } from "../api/auth";
import { ApiError } from "../api/client";
import { AuthLayout } from "../components/AuthLayout";
import { validateDisplayName, validateEmail, validatePassword, validateUsername } from "../validation";

type Field = "username" | "displayName" | "email" | "password";
type Values = Record<Field, string>;
type Errors = Partial<Record<Field, string | null>>;

const FIELDS: { name: Field; label: string; type?: string; autoComplete: string; hint?: string }[] = [
  { name: "username", label: "ユーザー名", autoComplete: "username", hint: "英数字と _ の3〜15文字。@ のあとに表示されます" },
  { name: "displayName", label: "表示名", autoComplete: "name" },
  { name: "email", label: "メールアドレス", type: "email", autoComplete: "email" },
  { name: "password", label: "パスワード", type: "password", autoComplete: "new-password", hint: "8文字以上" },
];

const RULES: Record<Field, (value: string) => string | null> = {
  username: validateUsername,
  displayName: validateDisplayName,
  email: validateEmail,
  password: validatePassword,
};

export function SignupPage() {
  const navigate = useNavigate();
  const [values, setValues] = useState<Values>({ username: "", displayName: "", email: "", password: "" });
  const [errors, setErrors] = useState<Errors>({});
  // 一度確かめた欄。そのあとは入力するたびに確かめ直す（打ち始めからエラーを出さないため）
  const [touched, setTouched] = useState<Partial<Record<Field, boolean>>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  // 開いたときに A4 を呼び、CSRF 対策のトークンを受け取る。ログイン済みならログイン後の画面へ移る
  useEffect(() => {
    authApi.me().then(
      () => navigate("/", { replace: true }),
      () => undefined,
    );
  }, [navigate]);

  const change = (name: Field, value: string) => {
    setValues((v) => ({ ...v, [name]: value }));
    if (touched[name]) setErrors((e) => ({ ...e, [name]: RULES[name](value) }));
  };

  // 入力欄から離れたときに確かめる。空のまま通り過ぎただけならまだ確かめない
  const blur = (name: Field) => {
    if (values[name] === "" && !touched[name]) return;
    setTouched((t) => ({ ...t, [name]: true }));
    setErrors((e) => ({ ...e, [name]: RULES[name](values[name]) }));
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setFormError(null);
    const next: Errors = {};
    for (const { name } of FIELDS) next[name] = RULES[name](values[name]);
    setErrors(next);
    setTouched({ username: true, displayName: true, email: true, password: true });
    if (Object.values(next).some(Boolean)) return;

    setSubmitting(true);
    try {
      await authApi.signup({ ...values, displayName: values.displayName.trim() });
      navigate("/", { replace: true });
    } catch (e) {
      const error = e instanceof ApiError ? e : new ApiError(0, "エラーが起きました");
      // 欄ごとのエラー（400 の入力の誤り・409 のすでに使われています）は、その欄の下に出す
      if (Object.keys(error.fields).length > 0) setErrors((prev) => ({ ...prev, ...error.fields }));
      else setFormError(error.message);
      setSubmitting(false);
    }
  };

  return (
    <AuthLayout>
      <Box component="form" noValidate onSubmit={submit}>
        <Stack spacing={2}>
          {formError && <Alert severity="error">{formError}</Alert>}
          {FIELDS.map(({ name, label, type, autoComplete, hint }) => (
            <TextField
              key={name}
              id={name}
              name={name}
              label={label}
              type={type}
              autoComplete={autoComplete}
              value={values[name]}
              onChange={(e) => change(name, e.target.value)}
              onBlur={() => blur(name)}
              error={Boolean(errors[name])}
              helperText={errors[name] || hint}
              fullWidth
            />
          ))}
          <Button type="submit" variant="contained" size="large" fullWidth disabled={submitting}>
            登録する
          </Button>
          <Link component={RouterLink} to="/login" align="center">
            アカウントをお持ちの方はこちら
          </Link>
        </Stack>
      </Box>
    </AuthLayout>
  );
}
