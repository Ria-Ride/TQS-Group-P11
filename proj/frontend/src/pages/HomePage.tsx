import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, Navigate } from "react-router";
import { loadSession } from "../auth/session";
import { useShell } from "../components/AppShell";
import { Icon } from "../components/Icon";
import { LagoonScene } from "../components/LagoonScene";
import { StaffSummary } from "../components/StaffSummary";
import { TouristSummary } from "../components/TouristSummary";
import { destinationsOf } from "../navigation";

/** The start page: a greeting, what the user's role can do and how things are now. */
export function HomePage() {
  const { t } = useTranslation();
  const [session] = useState(loadSession);
  const { profile, profileFailed } = useShell();

  if (session === null) {
    return <Navigate to="/login" replace />;
  }

  if (profile === null) {
    return (
      <main className="page" aria-live="polite">
        {profileFailed ? (
          <p role="alert" className="form-error">
            {t("common.genericError")}
          </p>
        ) : (
          <p className="loading">{t("home.loading")}</p>
        )}
      </main>
    );
  }

  const tourist = profile.role === "END_USER";
  return (
    <main className="page">
      <header className={tourist ? "welcome welcome-scene" : "welcome"}>
        {tourist && <LagoonScene wide />}
        <h1>{t("home.hello", { name: profile.name })}</h1>
      </header>
      {!tourist && <StaffSummary profile={profile} token={session.accessToken} />}
      <ul className="tasks">
        {destinationsOf(profile).map(({ path, icon, title }) => (
          <li key={path} className="task">
            <span className="task-icon">
              <Icon name={icon} />
            </span>
            <Link to={path}>{t(title)}</Link>
          </li>
        ))}
      </ul>
      {tourist && <TouristSummary token={session.accessToken} />}
    </main>
  );
}
