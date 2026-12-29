import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthLoadingScreen } from "../features/auth/components/AuthLoadingScreen";
import { LoginPage } from "../features/auth/components/LoginPage";
import { ProtectedRoute } from "../features/auth/components/ProtectedRoute";
import { RegisterPage } from "../features/auth/components/RegisterPage";
import { useAuth } from "../features/auth/hooks/useAuth";
import { DashboardPage } from "../features/dashboard/components/DashboardPage";
import { LandingPage } from "../features/landing/components/LandingPage";
import { TransactionsHistoryPage } from "../features/transactions/components/TransactionsHistoryPage";

function HomeRoute() {
  const { status } = useAuth();

  if (status === "loading") {
    return <AuthLoadingScreen />;
  }

  if (status === "authenticated") {
    return <DashboardPage />;
  }

  return <LandingPage />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRoute />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/transactions" element={<TransactionsHistoryPage />} />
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
