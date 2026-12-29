import { MotionConfig } from "motion/react";
import { AuthProvider } from "../features/auth/hooks/AuthProvider";
import { AppRouter } from "./AppRouter";
import { ErrorBoundary } from "./ErrorBoundary";

export function App() {
  return (
    <MotionConfig reducedMotion="user">
      <ErrorBoundary>
        <AuthProvider>
          <AppRouter />
        </AuthProvider>
      </ErrorBoundary>
    </MotionConfig>
  );
}
