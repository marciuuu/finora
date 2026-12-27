import type { ReactNode } from "react";

export interface AuthPageShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer: ReactNode;
}

export function AuthPageShell({ title, subtitle, children, footer }: AuthPageShellProps) {
  return (
    <div className="flex min-h-dvh flex-col justify-center bg-bg px-5 py-8 text-text-primary">
      <main className="mx-auto w-full max-w-md space-y-6">
        <header className="space-y-2 text-center">
          <p className="text-h2 font-bold tracking-tight text-primary">Finora</p>
          <h1 className="text-h1 font-bold text-text-primary">{title}</h1>
          <p className="text-body-sm text-text-secondary">{subtitle}</p>
        </header>

        <section className="rounded-xl border border-border-subtle bg-surface p-5">
          {children}
        </section>

        <div className="flex justify-center">{footer}</div>
      </main>
    </div>
  );
}
