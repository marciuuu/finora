import { z } from "zod";

export const fieldErrorSchema = z.object({
  field: z.string(),
  message: z.string(),
});

export const problemDetailSchema = z.object({
  type: z.string().optional(),
  title: z.string().optional(),
  status: z.number().int().optional(),
  detail: z.string().optional(),
  instance: z.string().optional(),
  code: z.string().optional(),
  correlationId: z.string().optional(),
  errors: z.array(fieldErrorSchema).optional(),
});

export type ProblemDetail = z.infer<typeof problemDetailSchema>;

export interface ApiErrorParams {
  status: number;
  title: string;
  detail: string;
  code?: string;
  correlationId?: string;
  fieldErrors?: Record<string, string>;
  retryAfterSeconds?: number;
}

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string;
  readonly code?: string;
  readonly correlationId?: string;
  readonly fieldErrors: Readonly<Record<string, string>>;
  readonly retryAfterSeconds?: number;

  constructor(params: ApiErrorParams) {
    super(params.detail || params.title);
    this.name = "ApiError";
    this.status = params.status;
    this.title = params.title;
    this.detail = params.detail;
    this.code = params.code;
    this.correlationId = params.correlationId;
    this.fieldErrors = params.fieldErrors ?? {};
    this.retryAfterSeconds = params.retryAfterSeconds;
  }
}

export class NetworkError extends Error {
  constructor(message = "Não foi possível conectar ao servidor. Verifique sua conexão.") {
    super(message);
    this.name = "NetworkError";
  }
}

export function buildFieldErrorMap(
  errors?: ReadonlyArray<{ field: string; message: string }>,
): Record<string, string> {
  if (!errors || errors.length === 0) {
    return {};
  }
  const map: Record<string, string> = {};
  for (const item of errors) {
    if (!(item.field in map)) {
      map[item.field] = item.message;
    }
  }
  return map;
}

export function parseRetryAfterHeader(
  headerValue: string | null,
  nowMs: number = Date.now(),
): number | undefined {
  if (!headerValue) {
    return undefined;
  }
  const trimmed = headerValue.trim();
  if (/^\d+$/.test(trimmed)) {
    const parsedSeconds = Number.parseInt(trimmed, 10);
    return Number.isFinite(parsedSeconds) && parsedSeconds > 0 ? parsedSeconds : undefined;
  }

  const parsedDateMs = Date.parse(trimmed);
  if (!Number.isFinite(parsedDateMs)) {
    return undefined;
  }
  const deltaSeconds = Math.ceil((parsedDateMs - nowMs) / 1000);
  return deltaSeconds > 0 ? deltaSeconds : undefined;
}
