import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { LoginPage } from "../features/auth/components/LoginPage";
import { ProtectedRoute } from "../features/auth/components/ProtectedRoute";
import { RegisterPage } from "../features/auth/components/RegisterPage";
import { useAuth } from "../features/auth/hooks/useAuth";
import { DashboardPage } from "../features/dashboard/components/DashboardPage";
import { AppLayout } from "./AppLayout";

function TransactionsShellPage() {
  const { user, logout } = useAuth();
  return (
    <AppLayout
      userName={user?.name}
      onLogout={() => {
        void logout();
      }}
    >
      <section aria-labelledby="transactions-heading" className="space-y-4">
        <h1 id="transactions-heading" className="text-h1 font-bold text-text-primary">
          Movimentações
        </h1>
        <p className="text-body text-text-secondary">
          Consulte, filtre e gerencie seus lançamentos financeiros.
        </p>
      </section>
    </AppLayout>
  );
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/transactions" element={<TransactionsShellPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export function AppRouter() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
