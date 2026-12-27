import { AuthProvider } from "../features/auth/hooks/AuthProvider";
import { AppRouter } from "./AppRouter";
import { ErrorBoundary } from "./ErrorBoundary";

export function App() {
  return (
    <ErrorBoundary>
      <AuthProvider>
        <AppRouter />
      </AuthProvider>
    </ErrorBoundary>
  );
}
