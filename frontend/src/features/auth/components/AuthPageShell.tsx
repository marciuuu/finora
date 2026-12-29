import type { ReactNode } from "react";
import { X } from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router-dom";

export interface AuthPageShellProps {
  title: string;
  subtitle: string;
  switchPrompt: ReactNode;
  children: ReactNode;
}

export function AuthPageShell({
  title,
  subtitle,
  switchPrompt,
  children,
}: AuthPageShellProps) {
  return (
    <div className="flex min-h-dvh flex-col bg-surface text-text-primary">
      <header className="border-b border-border-subtle bg-surface">
        <div className="mx-auto flex w-full max-w-6xl items-center justify-between gap-4 px-5 py-3.5 sm:px-8">
          <Link
            to="/"
            className="inline-flex min-h-12 items-center gap-2.5 rounded-full pr-2 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
          >
            <span
              aria-hidden="true"
              className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-surface-hero text-body font-bold text-text-on-hero"
            >
              F
            </span>
            <span className="text-h2 font-bold tracking-tight text-text-primary">
              Finora
            </span>
          </Link>

          <Link
            to="/"
            aria-label="Voltar para a página inicial"
            className="inline-flex min-h-12 min-w-12 items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-subtle hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
          >
            <X className="h-5 w-5 shrink-0" aria-hidden="true" />
          </Link>
        </div>
      </header>

      <main className="flex flex-1 flex-col justify-center px-5 py-12 sm:py-16">
        <motion.div
          initial={{ opacity: 0.92, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.24, ease: "easeOut" }}
          className="mx-auto w-full max-w-md space-y-8"
        >
          <div className="space-y-3 text-center">
            <h1 className="text-h1 font-bold tracking-tight text-text-primary sm:text-display">
              {title}
            </h1>
            <p className="text-body-sm text-text-secondary">{subtitle}</p>
            <div className="flex justify-center pt-1">{switchPrompt}</div>
          </div>

          <section aria-label={title}>{children}</section>
        </motion.div>
      </main>
    </div>
  );
}
