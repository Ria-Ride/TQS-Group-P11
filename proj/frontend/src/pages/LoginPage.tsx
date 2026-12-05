import { useState } from "react";
import { Trans, useTranslation } from "react-i18next";
import { Link, useNavigate } from "react-router";
import { login } from "../api/auth";
import { ApiError, type FieldErrors } from "../api/client";
import { saveSession } from "../auth/session";
import { AuthLayout } from "../components/AuthLayout";
import { TextField } from "../components/TextField";
import { friendlyFieldErrors } from "./messages";

export function LoginPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    setSubmitting(true);
    setFieldErrors({});
    setFormError(null);
    try {
      const grant = await login({ email, password });
      saveSession({ userId: grant.userId, accessToken: grant.accessToken });
      navigate("/", { replace: true });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setFormError(t("login.invalidCredentials"));
      } else if (error instanceof ApiError && error.status === 400) {
        setFieldErrors(friendlyFieldErrors(error.fieldErrors, {
            email: t("login.emailMissing"),
            password: t("login.passwordMissing"),
          }));
      } else {
        setFormError(t("common.genericError"));
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout title={t("login.title")}>
      <form
        className="form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          void submit();
        }}
      >
        {formError && (
          <p role="alert" className="form-error">
            {formError}
          </p>
        )}
        <TextField
          id="email"
          label={t("login.email")}
          type="email"
          autoComplete="email"
          value={email}
          onChange={setEmail}
          error={fieldErrors.email}
        />
        <TextField
          id="password"
          label={t("login.password")}
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={setPassword}
          error={fieldErrors.password}
        />
        <button type="submit" className="button" disabled={submitting}>
          {t("login.title")}
        </button>
      </form>
      <p className="switch">
        <Trans i18nKey="login.newHere" components={{ a: <Link to="/register" /> }} />
      </p>
    </AuthLayout>
  );
}