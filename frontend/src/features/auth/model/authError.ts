import type { ZodError } from "zod";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";

export interface AuthFormFeedback {
  message: string;
  isRetryable: boolean;
  fieldErrors: Record<string, string>;
}

const NETWORK_ERROR_MESSAGE =
  "Não foi possível conectar ao servidor. Verifique sua conexão.";
const SERVER_ERROR_MESSAGE =
  "Não foi possível concluir a operação agora. Tente novamente.";
const GENERIC_ERROR_MESSAGE =
  "Não foi possível concluir a operação. Tente novamente.";
const VALIDATION_ERROR_MESSAGE = "Verifique os campos destacados.";

const SAFE_FIELD_MESSAGES: Record<"login" | "register", Readonly<Record<string, string>>> = {
  login: {
    email: "Informe um e-mail válido.",
    password: "Informe sua senha.",
  },
  register: {
    name: "Informe seu nome completo (mínimo de 2 caracteres).",
    email: "Informe um e-mail válido.",
    password: "A senha deve ter no mínimo 8 caracteres, com letra e número.",
  },
};

export function extractZodFieldErrors(error: ZodError): Record<string, string> {
  const fieldErrors: Record<string, string> = {};
  for (const issue of error.issues) {
    const field = issue.path[0];
    if (typeof field === "string" && !(field in fieldErrors)) {
      fieldErrors[field] = issue.message;
    }
  }
  return fieldErrors;
}

function formatRateLimitMessage(retryAfterSeconds?: number): string {
  if (retryAfterSeconds && Number.isInteger(retryAfterSeconds) && retryAfterSeconds > 0) {
    return `Muitas tentativas. Aguarde ${retryAfterSeconds} segundos e tente novamente.`;
  }
  return "Muitas tentativas. Aguarde alguns instantes e tente novamente.";
}

function extractSafeFieldErrors(
  rawFieldErrors: Readonly<Record<string, string>>,
  flow: "login" | "register",
): Record<string, string> {
  const allowlist = SAFE_FIELD_MESSAGES[flow];
  const safeErrors: Record<string, string> = {};
  for (const field of Object.keys(rawFieldErrors)) {
    const safeMessage = allowlist[field];
    if (safeMessage) {
      safeErrors[field] = safeMessage;
    }
  }
  return safeErrors;
}

export function mapAuthSubmitError(
  error: unknown,
  flow: "login" | "register",
): AuthFormFeedback {
  if (error instanceof NetworkError) {
    return { message: NETWORK_ERROR_MESSAGE, isRetryable: true, fieldErrors: {} };
  }

  if (error instanceof ApiError) {
    if (flow === "login" && error.status === 401) {
      return { message: "E-mail ou senha inválidos.", isRetryable: false, fieldErrors: {} };
    }
    if (flow === "register" && error.status === 409) {
      return { message: "Este e-mail já está cadastrado.", isRetryable: false, fieldErrors: {} };
    }
    if (error.status === 429) {
      return {
        message: formatRateLimitMessage(error.retryAfterSeconds),
        isRetryable: false,
        fieldErrors: {},
      };
    }
    if (error.status === 400 || error.status === 422) {
      return {
        message: VALIDATION_ERROR_MESSAGE,
        isRetryable: false,
        fieldErrors: extractSafeFieldErrors(error.fieldErrors, flow),
      };
    }
    if (error.status >= 500) {
      return { message: SERVER_ERROR_MESSAGE, isRetryable: true, fieldErrors: {} };
    }
    return { message: GENERIC_ERROR_MESSAGE, isRetryable: false, fieldErrors: {} };
  }

  return { message: GENERIC_ERROR_MESSAGE, isRetryable: true, fieldErrors: {} };
}
