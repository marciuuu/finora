import { ArrowRight } from "lucide-react";
import { motion } from "motion/react";
import { useNavigate } from "react-router-dom";

export interface SuccessConfirmationViewProps {
  title?: string;
  subtitle?: string;
  actionLabel?: string;
  actionTo?: string;
  onAction?: () => void;
}

export function SuccessConfirmationView({
  title = "Conta criada com sucesso",
  subtitle = "Tudo pronto para acompanhar suas receitas, despesas e categorias em um só lugar.",
  actionLabel = "Ir para o painel",
  actionTo = "/dashboard",
  onAction,
}: SuccessConfirmationViewProps) {
  const navigate = useNavigate();

  function handleAction(): void {
    if (onAction) {
      onAction();
      return;
    }
    void navigate(actionTo, { replace: true });
  }

  return (
    <main className="flex min-h-dvh flex-col items-center justify-center bg-confirmation-bg px-6 py-12 text-text-on-hero">
      <motion.div
        initial={{ opacity: 0.92, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.28, ease: "easeOut" }}
        className="mx-auto flex w-full max-w-md flex-col items-center text-center"
      >
        <motion.div
          aria-hidden="true"
          initial={{ scale: 0.85 }}
          animate={{ scale: 1 }}
          transition={{ type: "spring", stiffness: 260, damping: 20 }}
          className="mb-8 flex h-24 w-24 items-center justify-center rounded-full border border-border-hero bg-confirmation-ring"
        >
          <svg
            viewBox="0 0 48 48"
            className="h-12 w-12"
            fill="none"
            aria-hidden="true"
          >
            <motion.path
              d="M12 25.5L20.5 34L36 16"
              stroke="var(--color-confirmation-accent)"
              strokeWidth="4"
              strokeLinecap="round"
              strokeLinejoin="round"
              initial={{ pathLength: 0 }}
              animate={{ pathLength: 1 }}
              transition={{ duration: 0.45, delay: 0.12, ease: "easeOut" }}
            />
          </svg>
        </motion.div>

        <h1 className="text-display font-bold tracking-tight text-text-on-hero">
          {title}
        </h1>

        <p className="mt-3 text-body text-text-on-hero-muted">{subtitle}</p>

        <div className="mt-10 w-full">
          <motion.button
            type="button"
            whileTap={{ scale: 0.98 }}
            transition={{ duration: 0.12 }}
            onClick={handleAction}
            className="inline-flex min-h-12 w-full cursor-pointer items-center justify-center gap-2 rounded-full bg-cta-on-hero px-6 py-3.5 text-body font-semibold text-cta-on-hero-text transition-colors hover:bg-cta-on-hero-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring-on-hero"
          >
            <span>{actionLabel}</span>
            <ArrowRight className="h-5 w-5 shrink-0" aria-hidden="true" />
          </motion.button>
        </div>
      </motion.div>
    </main>
  );
}
