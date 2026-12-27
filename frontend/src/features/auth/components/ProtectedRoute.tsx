import { Loader2 } from "lucide-react";
import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../hooks/useAuth";

export function ProtectedRoute() {
  const { status } = useAuth();
  const location = useLocation();

  if (status === "loading") {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-bg px-5 text-text-primary">
        <div
          role="status"
          aria-busy="true"
          aria-live="polite"
          className="flex items-center gap-3 rounded-xl border border-border-subtle bg-surface px-5 py-4 text-body-sm font-medium text-text-secondary"
        >
          <Loader2 className="h-5 w-5 animate-spin text-primary" aria-hidden="true" />
          <span>Verificando sua sessão...</span>
        </div>
      </main>
    );
  }

  if (status === "unauthenticated") {
    const targetPath = `${location.pathname}${location.search}`;
    return <Navigate to="/login" replace state={{ from: targetPath }} />;
  }

  return <Outlet />;
}
