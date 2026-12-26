import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AppLayout } from "./AppLayout";

function DashboardShellPage() {
  return (
    <AppLayout>
      <section aria-labelledby="dashboard-heading" className="space-y-4">
        <h1 id="dashboard-heading" className="text-h1 font-bold text-text-primary">
          Painel financeiro
        </h1>
        <p className="text-body text-text-secondary">
          Acompanhe seu saldo, receitas e despesas do mês com clareza.
        </p>
      </section>
    </AppLayout>
  );
}

function TransactionsShellPage() {
  return (
    <AppLayout>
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
      <Route path="/" element={<DashboardShellPage />} />
      <Route path="/transactions" element={<TransactionsShellPage />} />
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
