import type { ReactNode } from "react";
import { GENERIC_ERROR } from "../pages/messages";

interface PageProps {
  title: string;
  /** The page's main action, at the right of the title. */
  action?: ReactNode;
  /** Has the page's changes read out by screen readers. */
  live?: boolean;
  children: ReactNode;
}

/** A page inside the shell: its title and, below, its panels. */
export function Page({ title, action, live = false, children }: PageProps) {
  return (
    <main className="page">
      <header className="page-header">
        <h1>{title}</h1>
        {action}
      </header>
      <div className="page-body" aria-live={live ? "polite" : undefined}>
        {children}
      </div>
    </main>
  );
}

const NO_ACCESS = "You do not have access to this page.";

interface PageStatusProps {
  state: "loading" | "forbidden" | "ready" | "error";
  /** What is being loaded, such as "Loading the fleet…". */
  loading: string;
}

/** What a staff page shows instead of its content while it has none. */
export function PageStatus({ state, loading }: PageStatusProps) {
  if (state === "loading") return <p className="loading">{loading}</p>;
  if (state === "ready") return null;
  return (
    <p role="alert" className="form-error">
      {state === "forbidden" ? NO_ACCESS : GENERIC_ERROR}
    </p>
  );
}
