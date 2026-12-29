import { motion } from "motion/react";

export interface AuthLoadingScreenProps {
  message?: string;
}

export function AuthLoadingScreen({
  message = "Verificando sua sessão...",
}: AuthLoadingScreenProps) {
  return (
    <main className="flex min-h-dvh items-center justify-center bg-bg px-5 text-text-primary">
      <div
        role="status"
        aria-busy="true"
        aria-live="polite"
        className="flex flex-col items-center gap-5 text-center"
      >
        <div className="relative flex items-center justify-center">
          <motion.span
            aria-hidden="true"
            animate={{ scale: [1, 1.18, 1], opacity: [0.35, 0.12, 0.35] }}
            transition={{ duration: 2, repeat: Infinity, ease: "easeInOut" }}
            className="absolute h-20 w-20 rounded-full bg-surface-subtle"
          />
          <motion.span
            aria-hidden="true"
            animate={{ scale: [1, 1.04, 1] }}
            transition={{ duration: 2, repeat: Infinity, ease: "easeInOut" }}
            className="relative inline-flex h-14 w-14 items-center justify-center rounded-full bg-surface-hero text-h1 font-bold text-text-on-hero shadow-hero"
          >
            F
          </motion.span>
        </div>

        <div className="space-y-1">
          <p className="text-h2 font-bold tracking-tight text-text-primary">
            Finora
          </p>
          <p className="text-body-sm font-medium text-text-secondary">
            {message}
          </p>
        </div>
      </div>
    </main>
  );
}
