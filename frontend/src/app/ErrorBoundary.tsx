import { Component, type ReactNode } from "react";
import { Alert, Button } from "../shared/components";

export interface ErrorBoundaryProps {
  children: ReactNode;
  onReset?: () => void;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  override state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  override componentDidCatch(): void {
    // Error boundary prevents unhandled crash without exposing stack traces to the user.
  }

  private readonly handleReset = () => {
    this.setState({ hasError: false });
    this.props.onReset?.();
  };

  override render(): ReactNode {
    if (this.state.hasError) {
      return (
        <main className="mx-auto flex min-h-dvh w-full max-w-md flex-col justify-center px-5 py-8">
          <Alert
            variant="error"
            title="Algo deu errado"
            action={
              <Button variant="primary" onClick={this.handleReset}>
                Tentar novamente
              </Button>
            }
          >
            Ocorreu um erro inesperado ao exibir esta tela. Você pode tentar novamente sem
            perder sua sessão.
          </Alert>
        </main>
      );
    }

    return this.props.children;
  }
}
