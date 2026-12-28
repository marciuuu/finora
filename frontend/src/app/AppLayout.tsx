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

function getUserInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const first = parts[0]?.[0] ?? "";
  const second = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? "") : "";
  return (first + second).toUpperCase() || "F";
}

function BrandWordmark() {
  return (
    <span className="inline-flex items-center gap-2.5">
      <span
        aria-hidden="true"
        className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-surface-subtle text-body font-bold text-primary"
      >
        F
      </span>
      <span className="text-h2 font-bold tracking-tight text-primary">Finora</span>
    </span>
  );
}

export function AppLayout({ children, userName, onLogout }: AppLayoutProps) {
  return (
    <div className="flex min-h-dvh bg-bg text-text-primary">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-full focus:bg-primary-strong focus:px-5 focus:py-3 focus:text-body-sm focus:font-semibold focus:text-text-on-primary"
      >
        Pular para o conteúdo principal
      </a>

      <aside
        aria-label="Menu lateral"
        className="hidden md:fixed md:inset-y-0 md:left-0 md:z-30 md:flex md:w-64 md:flex-col md:border-r md:border-border-subtle md:bg-surface"
      >
        <div className="px-6 py-6">
          <BrandWordmark />
        </div>

        <nav aria-label="Navegação principal" className="flex-1 space-y-1.5 px-4 py-2">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === "/"}
              className={({ isActive }) =>
                [
                  "flex min-h-12 items-center gap-3 rounded-full px-4 py-3 text-body-sm font-semibold transition-colors",
                  "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                  isActive
                    ? "bg-surface-subtle text-primary"
                    : "text-text-secondary hover:bg-bg hover:text-text-primary",
                ].join(" ")
              }
            >
              <NavIcon icon={item.icon} />
              <span>{item.label}</span>
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="flex min-h-dvh min-w-0 flex-1 flex-col md:pl-64">
        <header className="sticky top-0 z-20 border-b border-border-subtle bg-surface md:border-b-0 md:bg-bg">
          <div className="mx-auto flex w-full max-w-4xl items-center justify-between gap-4 px-5 py-3 md:px-8 md:pb-2 md:pt-5">
            <div className="md:hidden">
              <BrandWordmark />
            </div>

            <div className="ml-auto flex items-center gap-2">
              {userName && (
                <div className="flex items-center gap-2.5 pr-1">
                  <span
                    aria-hidden="true"
                    className="hidden h-9 w-9 shrink-0 items-center justify-center rounded-full border border-border-subtle bg-surface text-caption font-bold text-primary sm:inline-flex"
                  >
                    {getUserInitials(userName)}
                  </span>
                  <span className="hidden text-body-sm font-medium text-text-secondary sm:inline">
                    Olá, {userName}
                  </span>
                </div>
              )}

              {onLogout && (
                <button
                  type="button"
                  onClick={onLogout}
                  className="inline-flex min-h-12 min-w-12 items-center justify-center gap-2 rounded-full px-4 py-2 text-body-sm font-semibold text-text-secondary transition-colors hover:bg-surface-subtle hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring cursor-pointer"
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
          className="mx-auto w-full max-w-4xl flex-1 px-5 pb-24 pt-6 md:px-8 md:pb-10 md:pt-4"
        >
          {children}
        </main>
      </div>

      <nav
        aria-label="Navegação inferior"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-border-subtle bg-surface md:hidden"
      >
        <div className="mx-auto grid max-w-md grid-cols-2 gap-2 px-4 py-2">
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === "/"}
              className={({ isActive }) =>
                [
                  "flex min-h-12 items-center justify-center gap-2 rounded-full px-4 py-2 text-body-sm font-semibold transition-colors",
                  "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
                  isActive
                    ? "bg-surface-subtle text-primary"
                    : "text-text-secondary hover:bg-bg hover:text-text-primary",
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
