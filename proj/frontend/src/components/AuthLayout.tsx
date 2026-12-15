import type { ReactNode } from "react";
import { LagoonScene } from "./LagoonScene";
import { LanguageSelector } from "./LanguageSelector";
import { Logo } from "./Logo";

/** The lagoon beside the form: shared by registration and login. */
export function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return (
    <main className="auth">
      <div className="auth-scene">
        <LagoonScene />
        <Logo />
      </div>
      <div className="auth-side">
        <LanguageSelector />
        <section className="auth-form" aria-labelledby="page-title">
          <h1 id="page-title">{title}</h1>
          {children}
        </section>
      </div>
    </main>
  );
}
