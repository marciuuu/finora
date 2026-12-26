import type { ReactNode } from "react";
import { ArrowLeftRight, Home, LogOut } from "lucide-react";
import { NavLink } from "react-router-dom";

export interface AppLayoutProps {
  children: ReactNode;
  userName?: string;
  onLogout?: () => void;
}

interface NavDestination {
  to: string;
  label: string;
  icon: "home" | "transactions";
}

const NAV_ITEMS: ReadonlyArray<NavDestination> = [
  { to: "/", label: "Início", icon: "home" },
  { to: "/transactions", label: "Movimentações", icon: "transactions" },
];

function NavIcon({ icon }: { icon: NavDestination["icon"] }) {
  if (icon === "home") {
    return <Home className="h-5 w-5 shrink-0" aria-hidden="true" />;
  }
  return <ArrowLeftRight className="h-5 w-5 shrink-0" aria-hidden="true" />;
}

export function AppLayout({ children, userName, onLogout }: AppLayoutProps) {
  return (
    <div className="flex min-h-dvh flex-col bg-bg text-text-primary">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-lg focus:bg-primary-strong focus:px-4 focus:py-3 focus:text-text-on-primary"
      >
        Pular para o conteúdo principal
      </a>

      <header className="sticky top-0 z-30 border-b border-border-subtle bg-surface">
        <div className="mx-auto flex w-full max-w-3xl items-center justify-between gap-4 px-5 py-3">
          <div className="flex items-center gap-6">
            <span className="text-h2 font-bold tracking-tight text-primary">Finora</span>

            <nav aria-label="Navegação principal" className="hidden md:flex md:items-center md:gap-2">
              {NAV_ITEMS.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.to === "/"}
                  className={({ isActive }) =>
                    [
                      "inline-flex min-h-12 items-center gap-2 rounded-lg px-4 py-2 text-body-sm font-semibold transition-colors",
                      "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                      isActive
                        ? "bg-surface-subtle text-primary"
                        : "text-text-secondary hover:bg-surface-subtle hover:text-text-primary",
                    ].join(" ")
                  }
                >
                  <NavIcon icon={item.icon} />
                  <span>{item.label}</span>
                </NavLink>
              ))}
            </nav>
          </div>

          <div className="flex items-center gap-2">
            {userName && (
              <span className="hidden text-body-sm text-text-secondary sm:inline">
                Olá, {userName}
              </span>
            )}
            {onLogout && (
              <button
                type="button"
                onClick={onLogout}
                className="inline-flex min-h-12 min-w-12 items-center justify-center gap-2 rounded-lg px-3 py-2 text-body-sm font-semibold text-text-secondary hover:bg-surface-subtle hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring cursor-pointer"
              >
                <LogOut className="h-5 w-5 shrink-0" aria-hidden="true" />
                <span>Sair</span>
              </button>
            )}
          </div>
        </div>
      </header>

      <main
        id="main-content"
        className="mx-auto w-full max-w-3xl flex-1 px-5 pb-24 pt-6 md:pb-8"
      >
        {children}
      </main>

      <nav
        aria-label="Navegação inferior"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-border-subtle bg-surface md:hidden"
      >
        <div className="mx-auto grid max-w-3xl grid-cols-2 gap-2 px-4 py-2">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === "/"}
              className={({ isActive }) =>
                [
                  "flex min-h-12 flex-col items-center justify-center gap-1 rounded-lg px-3 py-1.5 text-caption font-semibold transition-colors",
                  "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                  isActive
                    ? "bg-surface-subtle text-primary"
                    : "text-text-secondary hover:bg-surface-subtle hover:text-text-primary",
                ].join(" ")
              }
            >
              <NavIcon icon={item.icon} />
              <span>{item.label}</span>
            </NavLink>
          ))}
        </div>
      </nav>
    </div>
  );
}
