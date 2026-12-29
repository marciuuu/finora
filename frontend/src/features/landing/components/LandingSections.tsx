import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent,
  type PointerEvent,
} from "react";
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  Calculator,
  Car,
  CheckCircle2,
  Film,
  HeartPulse,
  Home,
  Lock,
  Search,
  ShieldCheck,
  SlidersHorizontal,
  UserCheck,
  Utensils,
  Wallet,
  X,
} from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router-dom";

interface FeatureDetailCard {
  id: "balance" | "categories" | "filters";
  title: string;
  copy: string;
  detailLinkLabel: string;
  drawerTitle: string;
  drawerIntro: string;
  drawerPoints: ReadonlyArray<string>;
}

const FEATURE_CARDS: ReadonlyArray<FeatureDetailCard> = [
  {
    id: "balance",
    title: "Saldo mensal imediato",
    copy: "Veja seu saldo líquido atualizado a cada lançamento, com receitas e despesas separadas em reais.",
    detailLinkLabel: "Resumo mensal completo",
    drawerTitle: "Saldo mensal imediato",
    drawerIntro:
      "Cada lançamento salvo atualiza imediatamente seu painel mensal com receitas, despesas e saldo consolidado.",
    drawerPoints: [
      "Navegação rápida entre meses anteriores e atuais diretamente no painel.",
      "Destaque visual para saldo, entradas com sinal (+) e saídas com sinal (-).",
      "Cálculos em BRL com precisão decimal exata, sem distorções de arredondamento.",
    ],
  },
  {
    id: "categories",
    title: "Gastos por categoria",
    copy: "Entenda onde seu dinheiro se concentra com proporções claras e barras visuais por categoria.",
    detailLinkLabel: "Gráfico Donut interativo",
    drawerTitle: "Gastos por categoria",
    drawerIntro:
      "Identifique rapidamente onde o dinheiro está concentrado sem precisar montar tabelas ou fórmulas.",
    drawerPoints: [
      "Gráfico Donut em SVG sincronizado com a lista de categorias do mês.",
      "Barras de participação com percentual e valor exato em BRL.",
      "Categorias prontas para o dia a dia: Moradia, Alimentação, Transporte, Lazer e Saúde.",
    ],
  },
  {
    id: "filters",
    title: "Filtros rápidos e busca",
    copy: "Encontre qualquer lançamento por descrição, tipo, categoria ou intervalo de datas em segundos.",
    detailLinkLabel: "Busca, tipo e período",
    drawerTitle: "Filtros rápidos e busca",
    drawerIntro:
      "Seu histórico agrupado por data permite revisar, editar ou excluir lançamentos com segurança.",
    drawerPoints: [
      "Filtros combináveis por tipo (Todas, Receitas, Despesas), categoria e intervalo de datas.",
      "Busca instantânea por descrição ou categoria diretamente na tela de Movimentações.",
      "Confirmação explícita antes de excluir qualquer registro importante.",
    ],
  },
];

function BalanceArtwork() {
  return (
    <div
      aria-hidden="true"
      className="flex flex-col gap-3 rounded-md bg-surface-hero p-4 text-left text-text-on-hero"
    >
      <div className="flex items-center justify-between gap-2">
        <span className="text-caption font-medium text-text-on-hero-muted">
          Saldo do mês
        </span>
        <span className="rounded-full bg-surface/15 px-2.5 py-0.5 font-mono text-caption font-semibold text-text-on-hero">
          BRL
        </span>
      </div>
      <span className="font-display text-h1 font-bold tracking-tight tabular-nums text-text-on-hero">
        R$ 4.820,00
      </span>
      <div className="flex items-center gap-2 border-t border-text-on-hero/15 pt-2 text-caption tabular-nums text-text-on-hero-muted">
        <span>+ R$ 8.500</span>
        <span>·</span>
        <span>- R$ 3.680</span>
      </div>
    </div>
  );
}

function CategoryDonutArtwork() {
  return (
    <div
      aria-hidden="true"
      className="flex items-center gap-4 rounded-md border border-border-subtle bg-surface p-4 text-left"
    >
      <div className="relative flex h-20 w-20 shrink-0 items-center justify-center">
        <svg viewBox="0 0 80 80" className="h-full w-full -rotate-90">
          <circle
            cx="40"
            cy="40"
            r="30"
            fill="none"
            stroke="var(--color-chart-track)"
            strokeWidth="10"
          />
          <circle
            cx="40"
            cy="40"
            r="30"
            fill="none"
            stroke="var(--color-chart-1)"
            strokeWidth="10"
            strokeDasharray="98 188.5"
            strokeDashoffset="0"
          />
          <circle
            cx="40"
            cy="40"
            r="30"
            fill="none"
            stroke="var(--color-chart-2)"
            strokeWidth="10"
            strokeDasharray="50 188.5"
            strokeDashoffset="-100"
          />
          <circle
            cx="40"
            cy="40"
            r="30"
            fill="none"
            stroke="var(--color-chart-3)"
            strokeWidth="10"
            strokeDasharray="36 188.5"
            strokeDashoffset="-152"
          />
        </svg>
      </div>

      <div className="min-w-0 flex-1 space-y-1.5">
        <div className="flex items-center justify-between gap-2 text-caption">
          <span className="flex items-center gap-1.5 text-text-primary">
            <span
              className="h-2 w-2 shrink-0 rounded-full"
              style={{ backgroundColor: "var(--color-chart-1)" }}
            />
            Moradia
          </span>
          <span className="font-semibold tabular-nums text-text-primary">
            52,7%
          </span>
        </div>
        <div className="flex items-center justify-between gap-2 text-caption">
          <span className="flex items-center gap-1.5 text-text-primary">
            <span
              className="h-2 w-2 shrink-0 rounded-full"
              style={{ backgroundColor: "var(--color-chart-2)" }}
            />
            Alimentação
          </span>
          <span className="font-semibold tabular-nums text-text-primary">
            27,2%
          </span>
        </div>
        <div className="flex items-center justify-between gap-2 text-caption">
          <span className="flex items-center gap-1.5 text-text-primary">
            <span
              className="h-2 w-2 shrink-0 rounded-full"
              style={{ backgroundColor: "var(--color-chart-3)" }}
            />
            Transporte
          </span>
          <span className="font-semibold tabular-nums text-text-primary">
            12,5%
          </span>
        </div>
      </div>
    </div>
  );
}

function FiltersArtwork() {
  return (
    <div
      aria-hidden="true"
      className="flex flex-col gap-3 rounded-md border border-border-subtle bg-surface p-4 text-left"
    >
      <div className="flex items-center gap-2 rounded-sm border border-border-subtle bg-surface-low px-3 py-2 text-caption text-text-secondary">
        <Search className="h-4 w-4 shrink-0" aria-hidden="true" />
        <span className="truncate">Supermercado...</span>
      </div>

      <div className="flex flex-wrap items-center gap-1.5">
        <span className="rounded-full bg-surface-subtle px-3 py-1 text-caption font-semibold text-primary-strong">
          Todas
        </span>
        <span className="rounded-full border border-border-subtle bg-surface-low px-3 py-1 text-caption font-medium text-text-secondary">
          Receitas
        </span>
        <span className="rounded-full border border-border-subtle bg-surface-low px-3 py-1 text-caption font-medium text-text-secondary">
          Despesas
        </span>
      </div>
    </div>
  );
}

function FeatureArtwork({ id }: { id: FeatureDetailCard["id"] }) {
  switch (id) {
    case "balance":
      return <BalanceArtwork />;
    case "categories":
      return <CategoryDonutArtwork />;
    case "filters":
      return <FiltersArtwork />;
  }
}

export function LandingFeaturesSection() {
  const [openFeatureId, setOpenFeatureId] = useState<
    FeatureDetailCard["id"] | null
  >(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const closeButtonRef = useRef<HTMLButtonElement | null>(null);

  const activeFeature =
    FEATURE_CARDS.find((card) => card.id === openFeatureId) ?? null;

  useEffect(() => {
    if (!activeFeature) {
      return;
    }

    closeButtonRef.current?.focus();

    function handleKeyDown(event: globalThis.KeyboardEvent): void {
      if (event.key === "Escape") {
        setOpenFeatureId(null);
        triggerRef.current?.focus();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [activeFeature]);

  function handleCloseDrawer(): void {
    setOpenFeatureId(null);
    triggerRef.current?.focus();
  }

  return (
    <>
      <section
        id="recursos"
        aria-labelledby="landing-features-heading"
        className="scroll-mt-24 bg-surface text-text-primary"
      >
        <div className="mx-auto flex max-w-[1200px] flex-col gap-8 px-5 py-16 md:px-10 md:py-20">
          <div className="flex max-w-[640px] flex-col gap-2">
            <h2
              id="landing-features-heading"
              className="text-balance font-display text-h1 font-bold tracking-tight text-text-primary sm:text-display"
            >
              Clareza financeira sem excesso de telas
            </h2>
            <p className="text-pretty text-body text-text-secondary">
              Cada bloco foi desenhado para responder às três perguntas do seu
              mês: quanto entrou, para onde foi e quanto sobrou.
            </p>
          </div>

          <div className="grid grid-cols-1 items-stretch gap-6 md:grid-cols-3">
            {FEATURE_CARDS.map((card, index) => (
              <motion.article
                key={card.id}
                initial={{ opacity: 0.94, y: 8 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{
                  duration: 0.22,
                  delay: index * 0.05,
                  ease: "easeOut",
                }}
                className="flex h-full flex-col justify-between gap-6 rounded-lg border border-border-subtle bg-surface-low p-6"
              >
                <FeatureArtwork id={card.id} />

                <div className="flex flex-col gap-2">
                  <h3 className="text-h2 font-semibold text-text-primary">
                    {card.title}
                  </h3>
                  <p className="text-pretty text-body-sm text-text-secondary">
                    {card.copy}
                  </p>
                  <div className="pt-1">
                    <button
                      type="button"
                      onClick={(event) => {
                        triggerRef.current = event.currentTarget;
                        setOpenFeatureId(card.id);
                      }}
                      className="inline-flex min-h-12 cursor-pointer items-center gap-2 rounded-full px-1 text-body-sm font-semibold text-primary-strong transition-colors hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
                    >
                      <CheckCircle2
                        className="h-4 w-4 shrink-0 text-income"
                        aria-hidden="true"
                      />
                      <span className="underline underline-offset-4">
                        {card.detailLinkLabel}
                      </span>
                    </button>
                  </div>
                </div>
              </motion.article>
            ))}
          </div>
        </div>
      </section>

      {activeFeature && (
        <div
          role="presentation"
          className="fixed inset-0 z-50 flex justify-end bg-backdrop"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) {
              handleCloseDrawer();
            }
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="feature-drawer-title"
            className="flex h-full w-full max-w-md flex-col bg-surface text-text-primary shadow-hero"
          >
            <div className="flex items-center justify-between gap-3 border-b border-border-subtle px-6 py-5">
              <h3
                id="feature-drawer-title"
                className="font-display text-h2 font-bold text-text-primary"
              >
                {activeFeature.drawerTitle}
              </h3>
              <button
                ref={closeButtonRef}
                type="button"
                aria-label="Fechar detalhes"
                onClick={handleCloseDrawer}
                className="inline-flex min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full bg-surface-container text-text-primary transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
              >
                <X className="h-5 w-5 shrink-0" aria-hidden="true" />
              </button>
            </div>

            <div className="flex-1 space-y-6 overflow-y-auto px-6 py-6">
              <p className="text-body text-text-secondary">
                {activeFeature.drawerIntro}
              </p>

              <ul className="space-y-4">
                {activeFeature.drawerPoints.map((point) => (
                  <li key={point} className="flex items-start gap-3">
                    <CheckCircle2
                      className="mt-0.5 h-5 w-5 shrink-0 text-income"
                      aria-hidden="true"
                    />
                    <span className="text-body-sm text-text-primary">
                      {point}
                    </span>
                  </li>
                ))}
              </ul>
            </div>

            <div className="border-t border-border-subtle p-6">
              <Link
                to="/register"
                onClick={() => {
                  setOpenFeatureId(null);
                }}
                className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-full bg-surface-hero px-6 py-3 text-body-sm font-semibold text-text-on-hero transition-colors hover:bg-primary-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
              >
                <span>Criar conta gratuita</span>
                <ArrowRight className="h-5 w-5 shrink-0" aria-hidden="true" />
              </Link>
            </div>
          </div>
        </div>
      )}
    </>
  );
}

interface SecurityPillar {
  title: string;
  description: string;
  icon: "lock" | "isolation" | "precision";
}

const SECURITY_PILLARS: ReadonlyArray<SecurityPillar> = [
  {
    title: "Cookies HttpOnly e refresh rotativo",
    description:
      "Sessão renovada com segurança no servidor, sem gravar tokens sensíveis no armazenamento do navegador.",
    icon: "lock",
  },
  {
    title: "Isolamento rigoroso por usuário",
    description:
      "Cada lançamento, categoria e saldo pertence exclusivamente à sua conta autenticada.",
    icon: "isolation",
  },
  {
    title: "Precisão financeira em centavos",
    description:
      "Cálculos exatos em BRL com aritmética decimal precisa, sem arredondamentos imprecisos.",
    icon: "precision",
  },
];

function SecurityPillarIcon({ icon }: { icon: SecurityPillar["icon"] }) {
  const iconClass = "h-5 w-5 shrink-0";
  switch (icon) {
    case "lock":
      return <Lock className={iconClass} aria-hidden="true" />;
    case "isolation":
      return <UserCheck className={iconClass} aria-hidden="true" />;
    case "precision":
      return <Calculator className={iconClass} aria-hidden="true" />;
  }
}

export function LandingSecuritySection() {
  const [imageFailed, setImageFailed] = useState(false);

  return (
    <section
      id="seguranca"
      aria-labelledby="landing-security-heading"
      className="scroll-mt-24 border-t border-border-subtle bg-bg text-text-primary"
    >
      <div className="mx-auto grid max-w-[1200px] grid-cols-1 items-center gap-10 px-5 py-16 md:px-10 md:py-20 lg:grid-cols-12">
        <div className="lg:col-span-6">
          <div className="relative aspect-[4/5] w-full overflow-hidden rounded-3xl border border-border-subtle bg-surface-hero shadow-hero">
            {imageFailed ? (
              <div
                aria-hidden="true"
                className="flex h-full w-full flex-col items-center justify-center gap-4 p-8 text-center text-text-on-hero"
                style={{
                  backgroundImage:
                    "radial-gradient(circle at 50% 30%, var(--color-landing-glow), transparent 70%)",
                }}
              >
                <span className="inline-flex h-20 w-20 items-center justify-center rounded-full border border-border-hero bg-surface-hero-accent text-confirmation-accent">
                  <ShieldCheck className="h-10 w-10" aria-hidden="true" />
                </span>
                <p className="font-display text-h2 font-bold text-text-on-hero">
                  Proteção em cada acesso
                </p>
              </div>
            ) : (
              <img
                src="/images/landing-security.jpg"
                alt="Pessoa utilizando o Finora com tranquilidade e segurança"
                onError={() => {
                  setImageFailed(true);
                }}
                className="h-full w-full object-cover"
              />
            )}

            <div className="absolute inset-x-4 bottom-4 flex items-center gap-3 rounded-2xl border border-border-subtle bg-surface/95 px-4 py-3.5 text-text-primary shadow-card backdrop-blur-sm">
              <span
                aria-hidden="true"
                className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-surface-hero font-display text-body-sm font-bold text-text-on-hero"
              >
                F
              </span>
              <div className="min-w-0">
                <p className="text-body-sm font-bold text-text-primary">
                  Sessão protegida 24/7
                </p>
                <p className="text-caption text-text-secondary">
                  Autenticação com cookie HttpOnly
                </p>
              </div>
            </div>
          </div>
        </div>

        <div className="space-y-6 lg:col-span-6">
          <div className="space-y-3">
            <span className="inline-flex items-center gap-2 rounded-full bg-surface-subtle px-3.5 py-1.5 text-caption font-semibold text-primary-strong">
              <ShieldCheck className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>Segurança por padrão</span>
            </span>

            <h2
              id="landing-security-heading"
              className="font-display text-h1 font-bold uppercase tracking-tight leading-[1.05] text-text-primary sm:text-display"
            >
              Seguro em cada etapa
            </h2>

            <p className="max-w-xl text-pretty text-body text-text-secondary">
              Sua vida financeira merece privacidade desde o login até o
              fechamento do mês, com arquitetura pensada para proteger seus
              dados sem atrapalhar sua rotina.
            </p>
          </div>

          <ul className="divide-y divide-border-subtle border-y border-border-subtle">
            {SECURITY_PILLARS.map((pillar) => (
              <li
                key={pillar.title}
                className="flex items-start gap-4 py-5 first:pt-5 last:pb-5"
              >
                <span className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-surface text-primary-strong shadow-card">
                  <SecurityPillarIcon icon={pillar.icon} />
                </span>
                <div className="space-y-1">
                  <h3 className="text-body font-semibold text-text-primary">
                    {pillar.title}
                  </h3>
                  <p className="text-body-sm text-text-secondary">
                    {pillar.description}
                  </p>
                </div>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}

interface ScenarioCard {
  id: string;
  tag: string;
  quote: string;
  benefit: string;
  icons: readonly [
    | "utensils"
    | "home"
    | "car"
    | "film"
    | "heart-pulse"
    | "wallet"
    | "book-open"
    | "filters",
    | "utensils"
    | "home"
    | "car"
    | "film"
    | "heart-pulse"
    | "wallet"
    | "book-open"
    | "filters",
  ];
}

const SCENARIO_CARDS: ReadonlyArray<ScenarioCard> = [
  {
    id: "month-close",
    tag: "Fechamento do mês",
    quote:
      "Descubra em segundos quanto sobrou no mês e qual categoria pesou mais no orçamento.",
    benefit: "Saldo, receitas e despesas sempre sincronizados em BRL.",
    icons: ["home", "utensils"],
  },
  {
    id: "trip-budget",
    tag: "Planejamento de viagem",
    quote:
      "Acompanhe os gastos extras de lazer e transporte sem perder de vista as contas fixas.",
    benefit: "Gráfico Donut mostra na hora o peso de cada categoria.",
    icons: ["film", "car"],
  },
  {
    id: "daily-expenses",
    tag: "Rotina do dia a dia",
    quote:
      "Registre um almoço ou compra de farmácia em poucos toques e veja o impacto imediato.",
    benefit: "Lançamento rápido com categorias prontas e valores em reais.",
    icons: ["utensils", "heart-pulse"],
  },
  {
    id: "income-clarity",
    tag: "Salário e renda extra",
    quote:
      "Separe entradas de salário e projetos extras para saber exatamente sua margem real.",
    benefit: "Visão clara de entradas (+) e saídas (-) no mesmo painel.",
    icons: ["wallet", "book-open"],
  },
  {
    id: "history-review",
    tag: "Revisão do histórico",
    quote:
      "Precisa conferir um gasto de duas semanas atrás? Filtre por período ou descrição na hora.",
    benefit: "Histórico agrupado por data com edição e exclusão seguras.",
    icons: ["filters", "wallet"],
  },
];

function ScenarioIcon({ name }: { name: ScenarioCard["icons"][number] }) {
  const iconClass = "h-6 w-6 shrink-0";
  switch (name) {
    case "utensils":
      return <Utensils className={iconClass} aria-hidden="true" />;
    case "home":
      return <Home className={iconClass} aria-hidden="true" />;
    case "car":
      return <Car className={iconClass} aria-hidden="true" />;
    case "film":
      return <Film className={iconClass} aria-hidden="true" />;
    case "heart-pulse":
      return <HeartPulse className={iconClass} aria-hidden="true" />;
    case "wallet":
      return <Wallet className={iconClass} aria-hidden="true" />;
    case "book-open":
      return <BookOpen className={iconClass} aria-hidden="true" />;
    case "filters":
      return <SlidersHorizontal className={iconClass} aria-hidden="true" />;
  }
}

export function LandingScenariosCarousel() {
  const [activeIndex, setActiveIndex] = useState(0);
  const dragStartRef = useRef<{ x: number; y: number } | null>(null);

  const maxIndex = SCENARIO_CARDS.length - 1;

  function stepBy(delta: number): void {
    setActiveIndex((current) =>
      Math.max(0, Math.min(maxIndex, current + delta)),
    );
  }

  function handlePointerDown(event: PointerEvent<HTMLDivElement>): void {
    if (event.button !== 0) {
      return;
    }
    dragStartRef.current = { x: event.clientX, y: event.clientY };
  }

  function handlePointerUp(event: PointerEvent<HTMLDivElement>): void {
    const start = dragStartRef.current;
    if (!start) {
      return;
    }
    dragStartRef.current = null;
    const dx = event.clientX - start.x;
    const dy = event.clientY - start.y;
    if (Math.abs(dx) > 30 && Math.abs(dx) > Math.abs(dy)) {
      stepBy(dx < 0 ? 1 : -1);
    }
  }

  function handleCarouselKeyDown(
    event: KeyboardEvent<HTMLButtonElement>,
  ): void {
    if (event.key === "ArrowRight") {
      event.preventDefault();
      stepBy(1);
    } else if (event.key === "ArrowLeft") {
      event.preventDefault();
      stepBy(-1);
    }
  }

  return (
    <section
      id="cenarios"
      aria-labelledby="landing-scenarios-heading"
      className="overflow-hidden border-t border-border-subtle bg-surface text-text-primary"
    >
      <div
        role="region"
        aria-roledescription="carousel"
        aria-label="Cenários práticos com o Finora"
        className="mx-auto grid max-w-[1200px] grid-cols-1 gap-8 px-5 py-16 md:px-10 md:py-20 lg:grid-cols-12 lg:items-stretch"
      >
        <div className="flex flex-col justify-between gap-8 lg:col-span-5">
          <div className="space-y-3">
            <h2
              id="landing-scenarios-heading"
              className="font-display text-h1 font-bold uppercase tracking-tight leading-[1.05] text-text-primary sm:text-display"
            >
              Feito para a sua rotina
            </h2>
            <p className="text-body text-text-secondary">
              Veja como o Finora acompanha diferentes momentos do seu mês com
              simplicidade e precisão.
            </p>
          </div>

          <div className="flex items-center gap-3">
            <button
              type="button"
              aria-label="Cenário anterior"
              disabled={activeIndex === 0}
              onKeyDown={handleCarouselKeyDown}
              onClick={() => {
                stepBy(-1);
              }}
              className="inline-flex h-14 w-14 min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full bg-landing-mint text-landing-ink transition-colors hover:bg-landing-mint-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring disabled:cursor-not-allowed disabled:bg-border-subtle disabled:text-text-secondary"
            >
              <ArrowLeft className="h-6 w-6 shrink-0" aria-hidden="true" />
            </button>

            <button
              type="button"
              aria-label="Próximo cenário"
              disabled={activeIndex === maxIndex}
              onKeyDown={handleCarouselKeyDown}
              onClick={() => {
                stepBy(1);
              }}
              className="inline-flex h-14 w-14 min-h-12 min-w-12 cursor-pointer items-center justify-center rounded-full bg-landing-mint text-landing-ink transition-colors hover:bg-landing-mint-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring disabled:cursor-not-allowed disabled:bg-border-subtle disabled:text-text-secondary"
            >
              <ArrowRight className="h-6 w-6 shrink-0" aria-hidden="true" />
            </button>

            <span
              aria-live="polite"
              className="ml-2 font-mono text-body-sm font-medium tabular-nums text-text-secondary"
            >
              {activeIndex + 1} de {SCENARIO_CARDS.length}
            </span>
          </div>
        </div>

        <div className="min-w-0 overflow-hidden lg:col-span-7">
          <div
            onPointerDown={handlePointerDown}
            onPointerUp={handlePointerUp}
            onPointerCancel={() => {
              dragStartRef.current = null;
            }}
            className="flex cursor-grab select-none gap-5 transition-transform duration-300 ease-out active:cursor-grabbing"
            style={{
              transform: `translateX(-${activeIndex * 340}px)`,
            }}
          >
            {SCENARIO_CARDS.map((card, index) => {
              const isDeparted = index < activeIndex;
              return (
                <div
                  key={card.id}
                  role="group"
                  aria-roledescription="slide"
                  aria-label={`${index + 1} de ${SCENARIO_CARDS.length}: ${card.tag}`}
                  aria-hidden={isDeparted}
                  className={[
                    "flex min-h-[360px] w-[320px] shrink-0 flex-col justify-between gap-6 rounded-3xl border border-border-hero bg-surface-hero p-7 text-text-on-hero shadow-hero transition-opacity duration-300",
                    isDeparted ? "pointer-events-none opacity-0" : "opacity-100",
                  ].join(" ")}
                >
                  <div className="space-y-5">
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center" aria-hidden="true">
                        <span className="inline-flex h-12 w-12 items-center justify-center rounded-full border-2 border-surface-hero bg-landing-mint text-landing-ink">
                          <ScenarioIcon name={card.icons[0]} />
                        </span>
                        <span className="-ml-3 inline-flex h-12 w-12 items-center justify-center rounded-full border-2 border-surface-hero bg-surface-hero-accent text-confirmation-accent">
                          <ScenarioIcon name={card.icons[1]} />
                        </span>
                      </div>

                      <span className="rounded-full bg-surface-hero-accent px-3 py-1 text-caption font-semibold text-text-on-hero-muted">
                        {card.tag}
                      </span>
                    </div>

                    <div className="space-y-3">
                      <h3 className="font-display text-h2 font-bold leading-snug text-text-on-hero">
                        “{card.quote}”
                      </h3>
                      <p className="text-body-sm text-text-on-hero-muted">
                        {card.benefit}
                      </p>
                    </div>
                  </div>

                  <Link
                    to="/register"
                    tabIndex={isDeparted ? -1 : undefined}
                    className="inline-flex min-h-12 items-center justify-center gap-2 self-start rounded-full bg-landing-mint px-5 py-2.5 text-body-sm font-semibold text-landing-ink transition-colors hover:bg-landing-mint-hover focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring-on-hero"
                  >
                    <span>Testar no Finora</span>
                    <ArrowRight className="h-4 w-4 shrink-0" aria-hidden="true" />
                  </Link>
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}
