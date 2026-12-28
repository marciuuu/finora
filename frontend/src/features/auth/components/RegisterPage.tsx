import { useRef, useState, type SyntheticEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { Alert, Button, Input } from "../../../shared/components";
import { useAuth } from "../hooks/useAuth";
import {
  extractZodFieldErrors,
  mapAuthSubmitError,
  type AuthFormFeedback,
} from "../model/authError";
import { registerFormSchema } from "../model/authSchemas";
import { AuthPageShell } from "./AuthPageShell";
import { PasswordInput } from "./PasswordInput";

export function RegisterPage() {
  const { status, register } = useAuth();
  const navigate = useNavigate();

  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [submitFeedback, setSubmitFeedback] = useState<AuthFormFeedback | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const nameRef = useRef<HTMLInputElement>(null);
  const emailRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);

  if (status === "authenticated") {
    return <Navigate to="/" replace />;
  }

  function focusFirstInvalidField(errors: Record<string, string>): void {
    if (errors.name) {
      nameRef.current?.focus();
    } else if (errors.email) {
      emailRef.current?.focus();
    } else if (errors.password) {
      passwordRef.current?.focus();
    }
  }

  async function executeRegister(): Promise<void> {
    const parsed = registerFormSchema.safeParse({ name, email, password });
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
      await register(parsed.data);
      void navigate("/", { replace: true });
    } catch (error) {
      const feedback = mapAuthSubmitError(error, "register");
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
    void executeRegister();
  }

  return (
    <AuthPageShell
      title="Crie sua conta"
      subtitle="Organize suas finanças de um jeito simples e seguro."
      footer={
        <Link
          to="/login"
          className="inline-flex min-h-12 items-center justify-center rounded-full px-5 py-3 text-body-sm font-semibold text-primary transition-colors hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring"
        >
          Já tenho uma conta
        </Link>
      }
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        <Input
          ref={nameRef}
          label="Nome completo"
          type="text"
          name="name"
          autoComplete="name"
          value={name}
          onChange={(event) => {
            setName(event.target.value);
          }}
          error={fieldErrors.name}
          disabled={isSubmitting}
        />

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
          autoComplete="new-password"
          helperText="Mínimo de 8 caracteres, com letra e número."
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
                    void executeRegister();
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
          loadingText="Criando conta..."
        >
          Criar conta
        </Button>
      </form>
    </AuthPageShell>
  );
}
