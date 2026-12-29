import { useRef, useState, type SyntheticEvent } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import { Alert, Button, Input } from "../../../shared/components";
import { useAuth } from "../hooks/useAuth";
import {
  extractZodFieldErrors,
  mapAuthSubmitError,
  type AuthFormFeedback,
} from "../model/authError";
import { loginFormSchema } from "../model/authSchemas";
import { AuthPageShell } from "./AuthPageShell";
import { PasswordInput } from "./PasswordInput";

function resolveSafeRedirect(state: unknown): string {
  if (typeof state === "object" && state !== null && "from" in state) {
    const candidate = (state as { from?: unknown }).from;
    if (typeof candidate === "string" && candidate.startsWith("/") && !candidate.startsWith("//")) {
      return candidate;
    }
  }
  return "/";
}

export function LoginPage() {
  const { status, login } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitFeedback, setSubmitFeedback] = useState<AuthFormFeedback | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const emailRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);

  const redirectTo = resolveSafeRedirect(location.state);

  if (status === "authenticated") {
    return <Navigate to={redirectTo} replace />;
  }

  function focusFirstInvalidField(errors: Record<string, string>): void {
    if (errors.email) {
      emailRef.current?.focus();
    } else if (errors.password) {
      passwordRef.current?.focus();
    }
  }

  async function executeLogin(): Promise<void> {
    const parsed = loginFormSchema.safeParse({ email, password });
    if (!parsed.success) {
      const nextErrors = extractZodFieldErrors(parsed.error);
      setFieldErrors(nextErrors);
      setSubmitFeedback(null);
      focusFirstInvalidField(nextErrors);
      return;
    }

    setFieldErrors({});
    setSubmitFeedback(null);
    setIsSubmitting(true);

    try {
      await login(parsed.data);
      void navigate(redirectTo, { replace: true });
    } catch (error) {
      const feedback = mapAuthSubmitError(error, "login");
      setSubmitFeedback(feedback);
      if (Object.keys(feedback.fieldErrors).length > 0) {
        setFieldErrors(feedback.fieldErrors);
        focusFirstInvalidField(feedback.fieldErrors);
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  function handleSubmit(event: SyntheticEvent<HTMLFormElement>): void {
    event.preventDefault();
    void executeLogin();
  }

  return (
    <AuthPageShell
      title="Acesse sua conta"
      subtitle="Organize suas finanças de um jeito simples e seguro."
      switchPrompt={
        <Link
          to="/register"
          className="inline-flex min-h-12 items-center justify-center rounded-full px-5 py-2.5 text-body-sm font-semibold text-primary-strong underline decoration-border-subtle underline-offset-4 transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
        >
          Ainda não tem conta? Criar conta
        </Link>
      }
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        <Input
          ref={emailRef}
          label="E-mail"
          type="email"
          name="email"
          autoComplete="email"
          value={email}
          onChange={(event) => {
            setEmail(event.target.value);
          }}
          error={fieldErrors.email}
          disabled={isSubmitting}
        />

        <PasswordInput
          ref={passwordRef}
          label="Senha"
          name="password"
          autoComplete="current-password"
          value={password}
          onChange={(event) => {
            setPassword(event.target.value);
          }}
          error={fieldErrors.password}
          disabled={isSubmitting}
        />

        {submitFeedback && (
          <Alert
            variant="error"
            action={
              submitFeedback.isRetryable ? (
                <Button
                  variant="secondary"
                  onClick={() => {
                    void executeLogin();
                  }}
                >
                  Tentar novamente
                </Button>
              ) : undefined
            }
          >
            {submitFeedback.message}
          </Alert>
        )}

        <Button
          type="submit"
          fullWidth
          isLoading={isSubmitting}
          loadingText="Entrando..."
        >
          Entrar
        </Button>
      </form>
    </AuthPageShell>
  );
}
