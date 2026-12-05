import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, Navigate, useNavigate } from "react-router";
import { getProfile, type UserProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { clearSession, loadSession } from "../auth/session";
import { LanguageSelector } from "../components/LanguageSelector";
import { Logo } from "../components/Logo";

export function HomePage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (session === null) {
      return;
    }
    // Ignore a late answer if the page was left meanwhile.
    let active = true;
    getProfile(session.userId, session.accessToken)
      .then((loaded) => {
        if (active) setProfile(loaded);
      })
      .catch((failure: unknown) => {
        if (!active) return;
        if (failure instanceof ApiError && failure.status === 401) {
          clearSession(); // expired or invalid token
          navigate("/login", { replace: true });
        } else {
          setError(t("common.genericError"));
        }
      });
    return () => {
      active = false;
    };
  }, [session, navigate, t]);

  if (session === null) {
    return <Navigate to="/login" replace />;
  }

  function logOut() {
    clearSession();
    navigate("/login", { replace: true });
  }

  return (
    <main className="page">
      <Logo />
      <LanguageSelector />
      <section className="card" aria-live="polite">
        {profile && (
          <>
            <h1>{t("home.hello", { name: profile.name })}</h1>
            <p className="muted">{t("home.loggedInAs", { email: profile.email })}</p>
            <div className="home-actions">
              {profile.role === "END_USER" && (
                <Link className="button" to="/passes/buy">
                  {t("common.buyPass")}
                </Link>
              )}
              <Link className="button" to="/vehicles/search">
                {t("common.findVehicle")}
              </Link>
              {profile.role === "END_USER" && (
                <Link className="button" to="/bookings">
                  {t("common.myRides")}
                </Link>
              )}
              {(profile.role === "OPERATOR" || profile.role === "ADMIN") && (
                <Link className="button" to="/operator/dashboard">
                  {t("home.operatorDashboard")}
                </Link>
              )}
              {(profile.role === "OPERATOR" || profile.role === "ADMIN") && (
                <Link className="button" to="/operator/fleet">
                  {t("home.manageFleet")}
                </Link>
              )}
              {(profile.role === "OPERATOR" || profile.role === "ADMIN") && (
                <Link className="button" to="/operator/tickets">
                  {t("home.maintenanceTickets")}
                </Link>
              )}
              {profile.role === "OPERATOR" && profile.fieldTechnician === true && (
                <Link className="button" to="/technician/tickets">
                  {t("home.myTickets")}
                </Link>
              )}
              {(profile.role === "CLIENT_MANAGER" || profile.role === "ADMIN") && (
                <Link className="button" to="/client">
                  {t("home.manageService")}
                </Link>
              )}
              {(profile.role === "CLIENT_MANAGER" || profile.role === "ADMIN") && (
                <Link className="button" to="/client/kpis">
                  {t("home.serviceKpis")}
                </Link>
              )}
              {profile.role === "ADMIN" && (
                <Link className="button" to="/admin/users">
                  {t("home.manageAccounts")}
                </Link>
              )}
            </div>
          </>
        )}
        {!profile && error && (
          <p role="alert" className="form-error">
            {error}
          </p>
        )}
        {!profile && !error && <p>{t("home.loading")}</p>}
        <button type="button" className="button button-secondary" onClick={logOut}>
          {t("home.logOut")}
        </button>
      </section>
    </main>
  );
}