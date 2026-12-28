import type { ReactNode } from "react";

export interface AuthPageShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer: ReactNode;
}

export function AuthPageShell({ title, subtitle, children, footer }: AuthPageShellProps) {
  return (
    <div className="flex min-h-dvh flex-col bg-surface text-text-primary">
      <header className="border-b border-border-subtle bg-surface">
        <div className="mx-auto flex w-full max-w-4xl items-center justify-center px-5 py-4 sm:justify-start sm:px-8">
          <span className="inline-flex items-center gap-2.5">
            <span
              aria-hidden="true"
              className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-surface-subtle text-body-sm font-bold text-primary"
            >
              F
            </span>
            <span className="text-h2 font-bold tracking-tight text-primary">Finora</span>
          </span>
        </div>
      </header>

      <main className="flex flex-1 flex-col justify-center px-5 py-10 sm:py-14">
        <div className="mx-auto w-full max-w-md space-y-8">
          <div className="space-y-2 text-center">
            <h1 className="text-h1 font-bold tracking-tight text-text-primary">{title}</h1>
            <p className="text-body-sm text-text-secondary">{subtitle}</p>
          </div>

          <section aria-label={title}>{children}</section>

          <div className="flex justify-center border-t border-border-subtle pt-4">
            {footer}
          </div>
        </div>
      </main>
    </div>
  );
}
