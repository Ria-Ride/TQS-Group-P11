import { useState } from "react";
import { Trans, useTranslation } from "react-i18next";
import { Link, useNavigate } from "react-router";
import { registerGuest } from "../api/auth";
import { ApiError, type FieldErrors } from "../api/client";
import { saveSession } from "../auth/session";
import { AuthLayout } from "../components/AuthLayout";
import { TextField } from "../components/TextField";
import { friendlyFieldErrors } from "./messages";

export function RegisterPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [emailInUse, setEmailInUse] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    setSubmitting(true);
    setFieldErrors({});
    setFormError(null);
    setEmailInUse(false);
    try {
      const grant = await registerGuest({ name, email, password });
      saveSession({ userId: grant.userId, accessToken: grant.accessToken });
      navigate("/", { replace: true });
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        setEmailInUse(true);
        setFieldErrors({ email: t("register.emailInUse") });
      } else if (error instanceof ApiError && error.status === 400) {
        setFieldErrors(friendlyFieldErrors(error.fieldErrors, {
            name: t("register.nameInvalid"),
            email: t("register.emailInvalid"),
            password: t("register.passwordInvalid"),
          }));
      } else {
        setFormError(t("common.genericError"));
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout title={t("register.title")}>
      <p className="muted">{t("register.intro")}</p>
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
          id="name"
          label={t("register.name")}
          autoComplete="name"
          value={name}
          onChange={setName}
          error={fieldErrors.name}
        />
        <TextField
          id="email"
          label={t("login.email")}
          type="email"
          autoComplete="email"
          value={email}
          onChange={setEmail}
          error={fieldErrors.email}
        >
          {emailInUse && (
            <Trans i18nKey="register.logInInstead" components={{ a: <Link to="/login" /> }} />
          )}
        </TextField>
        <TextField
          id="password"
          label={t("login.password")}
          type="password"
          autoComplete="new-password"
          value={password}
          onChange={setPassword}
          error={fieldErrors.password}
        />
        <button type="submit" className="button" disabled={submitting}>
          {t("register.submit")}
        </button>
      </form>
      <p className="switch">
        <Trans i18nKey="register.haveAccount" components={{ a: <Link to="/login" /> }} />
      </p>
    </AuthLayout>
  );
}