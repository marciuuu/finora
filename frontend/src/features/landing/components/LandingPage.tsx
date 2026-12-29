import { useEffect, useRef, useState } from "react";
import { ArrowRight, Lock, Menu, X } from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router-dom";
import {
  formatCurrencyBrl,
  formatExpenseBrl,
  formatIncomeBrl,
} from "../../../shared/formatters/currency";
import {
  LandingFeaturesSection,
  LandingScenariosCarousel,
  LandingSecuritySection,
} from "./LandingSections";

type PreviewScenarioId = "balanced" | "travel";

interface PreviewCategoryShare {
  name: string;
  percentage: number;
  colorVar: string;
}

interface PreviewScenario {
  id: PreviewScenarioId;
  label: string;
  monthLabel: string;
  balance: string;
  income: string;
  expense: string;
  topCategoryLabel: string;
  topCategoryColorVar: string;
  transactionsCountLabel: string;
  shares: ReadonlyArray<PreviewCategoryShare>;
}

const PREVIEW_SCENARIOS: ReadonlyArray<PreviewScenario> = [
  {
    id: "balanced",
    label: "Mês equilibrado",
    monthLabel: "Exemplo · Dezembro",
    balance: "4820.00",
    income: "8500.00",
    expense: "3680.00",
    topCategoryLabel: "Maior categoria: Moradia (52,7%)",
    topCategoryColorVar: "var(--color-chart-1)",
    transactionsCountLabel: "14 movimentações no mês",
    shares: [
      { name: "Moradia", percentage: 53, colorVar: "var(--color-chart-1)" },
      { name: "Alimentação", percentage: 27, colorVar: "var(--color-chart-2)" },
      { name: "Transporte", percentage: 13, colorVar: "var(--color-chart-3)" },
      { name: "Lazer", percentage: 7, colorVar: "var(--color-chart-4)" },
    ],
  },
  {
    id: "travel",
    label: "Mês de viagem",
    monthLabel: "Exemplo · Julho",
    balance: "2150.00",
    income: "8500.00",
    expense: "6350.00",
    topCategoryLabel: "Maior categoria: Lazer (41,2%)",
    topCategoryColorVar: "var(--color-chart-2)",
    transactionsCountLabel: "21 movimentações no mês",
    shares: [
      { name: "Lazer", percentage: 41, colorVar: "var(--color-chart-2)" },
      { name: "Moradia", percentage: 31, colorVar: "var(--color-chart-1)" },
      { name: "Alimentação", percentage: 18, colorVar: "var(--color-chart-3)" },
      { name: "Transporte", percentage: 10, colorVar: "var(--color-chart-4)" },
    ],
  },
];

function LandingNavbar() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const menuButtonRef = useRef<HTMLButtonElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!mobileOpen) {
      return;
    }

    closeButtonRef.current?.focus();

    function handleKeyDown(event: KeyboardEvent): void {
      if (event.key === "Escape") {
        setMobileOpen(false);
        menuButtonRef.current?.focus();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [mobileOpen]);

  function closeMobileMenu(): void {
    setMobileOpen(false);
    menuButtonRef.current?.focus();
  }

  return (
    <>
      <header className="sticky top-0 z-30 border-b border-landing-ink/10 bg-landing-mint text-landing-ink">
        <div className="mx-auto flex h-[66px] w-full max-w-[1200px] items-center justify-between gap-4 px-5 md:h-[76px] md:px-10">
          <div className="flex items-center gap-8">
            <Link
              to="/"
              className="inline-flex min-h-12 items-center gap-3 rounded-full pr-2 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink"
            >
              <span
                aria-hidden="true"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-surface-hero font-display text-body font-bold text-text-on-hero"
              >
                F
              </span>
              <span className="font-display text-h2 font-bold tracking-tight text-landing-ink">
                Finora
              </span>
            </Link>

            <nav
              aria-label="Navegação da página inicial"
              className="hidden items-center gap-2 md:flex"
            >
              <a
                href="#recursos"
                className="inline-flex min-h-12 items-center justify-center rounded-full px-4 py-2 text-body-sm font-semibold text-landing-ink transition-colors hover:bg-landing-pill-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink"
              >
                Recursos
              </a>
              <a
                href="#seguranca"
                className="inline-flex min-h-12 items-center justify-center rounded-full px-4 py-2 text-body-sm font-semibold text-landing-ink transition-colors hover:bg-landing-pill-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink"
              >
                Segurança
              </a>
            </nav>
          </div>

          <div className="flex items-center gap-3">
            <Link
              to="/login"
              className="hidden min-h-12 items-center justify-center rounded-full px-4 py-2 text-body-sm font-semibold text-landing-ink transition-colors hover:bg-landing-pill-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink md:inline-flex"
            >
              Entrar
            </Link>

            <Link
              to="/register"
              className="inline-flex min-h-12 items-center justify-center rounded-full border border-landing-ink bg-surface/80 px-6 py-2 text-body-sm font-semibold text-landing-ink transition-colors hover:bg-surface-hero hover:text-text-on-hero focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink"
            >
              Criar conta
            </Link>

            <button
              ref={menuButtonRef}
              type="button"
              aria-label="Abrir menu de navegação"
              aria-expanded={mobileOpen}
              aria-controls="landing-mobile-menu"
              onClick={() => {
                setMobileOpen(true);
              }}
              className="inline-flex min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full text-landing-ink transition-colors hover:bg-landing-pill-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink md:hidden"
            >
              <Menu className="h-5 w-5 shrink-0" aria-hidden="true" />
            </button>
          </div>
        </div>
      </header>

      {mobileOpen && (
        <div
          id="landing-mobile-menu"
          role="dialog"
          aria-modal="true"
          aria-label="Menu de navegação"
          className="fixed inset-0 z-50 flex flex-col bg-surface text-text-primary md:hidden"
        >
          <div className="flex h-[66px] items-center justify-between border-b border-border-subtle px-5">
            <span className="inline-flex items-center gap-3">
              <span
                aria-hidden="true"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-surface-hero font-display text-body font-bold text-text-on-hero"
              >
                F
              </span>
              <span className="font-display text-h2 font-bold tracking-tight text-text-primary">
                Finora
              </span>
            </span>

            <button
              ref={closeButtonRef}
              type="button"
              aria-label="Fechar menu de navegação"
              onClick={closeMobileMenu}
              className="inline-flex min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full text-text-secondary transition-colors hover:bg-surface-subtle hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
            >
              <X className="h-5 w-5 shrink-0" aria-hidden="true" />
            </button>
          </div>

          <div className="flex flex-1 flex-col gap-2 px-5 py-6">
            <a
              href="#recursos"
              onClick={() => {
                setMobileOpen(false);
              }}
              className="flex min-h-12 items-center rounded-xl px-4 text-h2 font-semibold text-text-primary transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
            >
              Recursos
            </a>
            <a
              href="#seguranca"
              onClick={() => {
                setMobileOpen(false);
              }}
              className="flex min-h-12 items-center rounded-xl px-4 text-h2 font-semibold text-text-primary transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
            >
              Segurança
            </a>
            <Link
              to="/login"
              onClick={() => {
                setMobileOpen(false);
              }}
              className="flex min-h-12 items-center rounded-xl px-4 text-h2 font-semibold text-text-primary transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
            >
              Entrar
            </Link>
          </div>

          <div className="border-t border-border-subtle p-5">
            <Link
              to="/register"
              onClick={() => {
                setMobileOpen(false);
              }}
              className="inline-flex min-h-12 w-full items-center justify-center rounded-full bg-surface-hero px-6 py-3 text-body font-semibold text-text-on-hero transition-colors hover:bg-primary-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
            >
              Criar minha conta
            </Link>
          </div>
        </div>
      )}
    </>
  );
}

function FinoraPreviewCard() {
  const [scenarioId, setScenarioId] = useState<PreviewScenarioId>("balanced");

  const scenario =
    PREVIEW_SCENARIOS.find((item) => item.id === scenarioId) ??
    PREVIEW_SCENARIOS[0];

  if (!scenario) {
    return null;
  }

  const distributionAriaLabel = `Distribuição de gastos (${scenario.label}): ${scenario.shares
    .map((share) => `${share.name} ${share.percentage}%`)
    .join(", ")}`;

  return (
    <motion.article
      initial={{ opacity: 0.94, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, delay: 0.05, ease: "easeOut" }}
      className="mt-4 flex w-full max-w-[780px] flex-col gap-6 rounded-xl border border-border-subtle bg-surface p-6 text-left text-text-primary shadow-card"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-surface-container px-3 py-1 text-caption font-medium text-text-secondary">
          <Lock className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{scenario.monthLabel}</span>
        </span>

        <div
          role="group"
          aria-label="Cenário do mês"
          className="inline-flex items-center gap-1 rounded-full bg-surface-container p-1"
        >
          {PREVIEW_SCENARIOS.map((option) => {
            const isSelected = option.id === scenario.id;
            return (
              <button
                key={option.id}
                type="button"
                aria-pressed={isSelected}
                onClick={() => {
                  setScenarioId(option.id);
                }}
                className={[
                  "min-h-12 cursor-pointer rounded-full px-4 py-2 text-caption font-semibold transition-colors",
                  "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                  isSelected
                    ? "bg-surface-hero text-text-on-hero"
                    : "text-text-secondary hover:text-text-primary",
                ].join(" ")}
              >
                {option.label}
              </button>
            );
          })}
        </div>
      </div>

      <div className="grid grid-cols-1 items-end gap-4 pt-1 sm:grid-cols-12">
        <div className="flex flex-col gap-1 sm:col-span-5">
          <span className="text-body-sm text-text-secondary">Saldo do mês</span>
          <span className="font-display text-display font-bold tracking-tight tabular-nums text-text-primary">
            {formatCurrencyBrl(scenario.balance)}
          </span>
        </div>

        <div className="grid grid-cols-2 gap-3 sm:col-span-7">
          <div className="flex flex-col gap-1 rounded-md border border-border-subtle bg-surface p-3.5">
            <span className="text-caption font-medium text-text-secondary">
              Receitas
            </span>
            <span className="text-h2 font-semibold tabular-nums text-income">
              {formatIncomeBrl(scenario.income)}
            </span>
          </div>

          <div className="flex flex-col gap-1 rounded-md border border-border-subtle bg-surface p-3.5">
            <span className="text-caption font-medium text-text-secondary">
              Despesas
            </span>
            <span className="text-h2 font-semibold tabular-nums text-expense">
              {formatExpenseBrl(scenario.expense)}
            </span>
          </div>
        </div>
      </div>

      <div className="space-y-3 border-t border-border-subtle pt-4">
        <div
          role="img"
          aria-label={distributionAriaLabel}
          className="flex h-2.5 w-full overflow-hidden rounded-full bg-surface-container"
        >
          {scenario.shares.map((share) => (
            <span
              key={share.name}
              className="h-full transition-all duration-300"
              style={{
                width: `${share.percentage}%`,
                backgroundColor: share.colorVar,
              }}
            />
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <span
              aria-hidden="true"
              className="h-2.5 w-2.5 shrink-0 rounded-full"
              style={{ backgroundColor: scenario.topCategoryColorVar }}
            />
            <span className="text-body-sm text-text-secondary">
              {scenario.topCategoryLabel}
            </span>
          </div>
          <span className="text-caption font-medium tabular-nums text-text-secondary">
            {scenario.transactionsCountLabel}
          </span>
        </div>
      </div>
    </motion.article>
  );
}

export function LandingPage() {
  return (
    <div className="flex min-h-dvh flex-col bg-surface text-text-primary">
      <LandingNavbar />

      <main id="main-content" className="flex-1">
        <section
          aria-labelledby="landing-hero-heading"
          className="bg-landing-mint px-5 pb-14 pt-12 text-landing-ink sm:pb-16 sm:pt-16 md:px-10"
        >
          <div className="mx-auto flex max-w-[1200px] flex-col items-center gap-6 text-center">
            <motion.div
              initial={{ opacity: 0.94, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.22, ease: "easeOut" }}
              className="flex flex-col items-center gap-5"
            >
              <h1
                id="landing-hero-heading"
                className="max-w-[780px] text-balance font-display text-4xl font-bold uppercase tracking-tight leading-[1.05] text-landing-ink sm:text-[56px] sm:leading-[60px]"
              >
                Seu dinheiro, finalmente organizado.
              </h1>

              <p className="max-w-[600px] text-pretty text-body font-medium text-landing-ink-muted sm:text-h2">
                Acompanhe receitas, despesas e categorias em reais com clareza
                imediata — sem planilhas e sem complicação.
              </p>

              <div className="flex flex-col items-center justify-center gap-4 pt-1 sm:flex-row sm:gap-6">
                <Link
                  to="/register"
                  className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-full bg-surface-hero px-7 py-3 text-body-sm font-semibold text-text-on-hero transition-colors hover:bg-primary-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink sm:w-auto"
                >
                  <span>Começar agora</span>
                  <ArrowRight className="h-5 w-5 shrink-0" aria-hidden="true" />
                </Link>

                <Link
                  to="/login"
                  className="inline-flex min-h-12 items-center justify-center rounded-full px-4 py-2 text-body-sm font-semibold text-landing-ink underline underline-offset-4 transition-colors hover:bg-landing-pill-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-landing-ink"
                >
                  Já tenho conta
                </Link>
              </div>
            </motion.div>

            <FinoraPreviewCard />
          </div>
        </section>

        <LandingFeaturesSection />

        <LandingSecuritySection />

        <LandingScenariosCarousel />
      </main>

      <footer className="mt-auto border-t border-border-subtle bg-bg">
        <div className="mx-auto flex w-full max-w-[1200px] flex-wrap items-center justify-between gap-3 px-5 py-6 text-caption text-text-secondary md:px-10">
          <span className="font-display font-bold text-text-primary">Finora</span>
          <span>Controle financeiro pessoal em BRL</span>
        </div>
      </footer>
    </div>
  );
}
