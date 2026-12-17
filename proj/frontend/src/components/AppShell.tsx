import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, NavLink, Outlet, useLocation, useNavigate, useOutletContext } from "react-router";
import { getProfile, type UserProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { clearSession, loadSession } from "../auth/session";
import { destinationsOf, isEnglishOnlyPath, isStaffPath } from "../navigation";
import { Icon } from "./Icon";
import { LanguageSelector } from "./LanguageSelector";
import { Logo } from "./Logo";

/** What the shell knows about the user, for the pages inside it. */
interface ShellContext {
  profile: UserProfile | null;
  profileFailed: boolean;
}

export function useShell(): ShellContext {
  return useOutletContext<ShellContext>();
}

/**
 * The frame around every page of a logged-in user: logo, the menu of their role, language and log
 * out. It stays in place while the pages inside change. Staff get a sidebar; tourists get a top
 * bar, which on a phone becomes tabs at the bottom (theme.css). Without a session it draws nothing
 * and the page itself sends the visitor to the login.
 */
export function AppShell() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [session] = useState(loadSession);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [profileFailed, setProfileFailed] = useState(false);

  useEffect(() => {
    if (session === null) return;
    // Ignore a late answer if the user logged out meanwhile.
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
          setProfileFailed(true);
        }
      });
    return () => {
      active = false;
    };
  }, [session, navigate]);

  // The shell stays while pages change, so the browser would keep the scroll of the last page.
  useEffect(() => {
    document.documentElement.scrollTop = 0;
  }, [pathname]);

  const context: ShellContext = { profile, profileFailed };
  if (session === null) {
    return <Outlet context={context} />;
  }

  const staff = profile === null ? isStaffPath(pathname) : profile.role !== "END_USER";

  function logOut() {
    clearSession();
    navigate("/login", { replace: true });
  }

  return (
    <div className={staff ? "shell shell-staff" : "shell shell-tourist"}>
      <a className="skip-link" href="#content">
        {t("nav.skip")}
      </a>
      <header className="shell-bar">
        <Link to="/" className="shell-logo">
          <Logo />
        </Link>
        <nav className="shell-nav" aria-label={t("nav.label")}>
          <NavLink to="/" end>
            <Icon name="home" />
            <span>{t("nav.home")}</span>
          </NavLink>
          {destinationsOf(profile).map(({ path, icon, id }) => (
            <NavLink key={path} to={path} end>
              <Icon name={icon} />
              <span>{t(`nav.${id}`)}</span>
            </NavLink>
          ))}
        </nav>
        <div className="shell-account">
          {!isEnglishOnlyPath(pathname) && <LanguageSelector />}
          <button type="button" className="log-out" onClick={logOut}>
            <Icon name="logout" />
            <span>{t("home.logOut")}</span>
          </button>
        </div>
      </header>
      <div id="content" className="shell-content" tabIndex={-1}>
        <Outlet context={context} />
      </div>
    </div>
  );
}
