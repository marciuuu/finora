import { describe, expect, it } from "vitest";
import { ZodError, z } from "zod";
import { ApiError, NetworkError } from "../../../shared/api/problemDetail";
import { extractZodFieldErrors, mapAuthSubmitError } from "./authError";

describe("mapAuthSubmitError (TDD)", () => {
  it("never exposes raw ApiError detail or title for unmapped statuses", () => {
    const error = new ApiError({
      status: 403,
      title: "Internal Policy Violation: tenant_db_lock",
      detail: "SQLSTATE 42501 permission denied for table users",
    });

    const feedback = mapAuthSubmitError(error, "login");

    expect(feedback.message).toBe("Não foi possível concluir a operação. Tente novamente.");
    expect(feedback.message).not.toContain("SQLSTATE");
    expect(feedback.message).not.toContain("Internal Policy");
    expect(feedback.fieldErrors).toEqual({});
  });

  it("maps 400 validation errors only to allowlisted fields with safe client messages", () => {
    const error = new ApiError({
      status: 400,
      title: "Bad Request",
      detail: "Constraint violation on users.email_key",
      fieldErrors: {
        email: "raw backend stack trace",
        internalColumn: "leak",
      },
    });

    const feedback = mapAuthSubmitError(error, "register");

    expect(feedback.message).toBe("Verifique os campos destacados.");
    expect(feedback.message).not.toContain("users.email_key");
    expect(feedback.fieldErrors).toEqual({
      email: "Informe um e-mail válido.",
    });
    expect("internalColumn" in feedback.fieldErrors).toBe(false);
  });

  it("maps 401 on login, 409 on register, 429, 5xx, and NetworkError safely", () => {
    expect(
      mapAuthSubmitError(
        new ApiError({ status: 401, title: "Raw", detail: "User not found in DB" }),
        "login",
      ),
    ).toEqual({
      message: "E-mail ou senha inválidos.",
      isRetryable: false,
      fieldErrors: {},
    });

    expect(
      mapAuthSubmitError(
        new ApiError({ status: 409, title: "Raw", detail: "duplicate key value" }),
        "register",
      ),
    ).toEqual({
      message: "Este e-mail já está cadastrado.",
      isRetryable: false,
      fieldErrors: {},
    });

    expect(
      mapAuthSubmitError(
        new ApiError({ status: 429, title: "Raw", detail: "Raw", retryAfterSeconds: 30 }),
        "login",
      ),
    ).toEqual({
      message: "Muitas tentativas. Aguarde 30 segundos e tente novamente.",
      isRetryable: false,
      fieldErrors: {},
    });

    expect(
      mapAuthSubmitError(
        new ApiError({ status: 500, title: "NullPointerException", detail: "at AuthController:42" }),
        "login",
      ),
    ).toEqual({
      message: "Não foi possível concluir a operação agora. Tente novamente.",
      isRetryable: true,
      fieldErrors: {},
    });

    expect(mapAuthSubmitError(new NetworkError("raw network error"), "login")).toEqual({
      message: "Não foi possível conectar ao servidor. Verifique sua conexão.",
      isRetryable: true,
      fieldErrors: {},
    });
  });

  it("enforces per-flow allowlists on 422 and isolates 401/409 by flow", () => {
    const login422 = mapAuthSubmitError(
      new ApiError({
        status: 422,
        title: "Unprocessable",
        detail: "Raw detail",
        fieldErrors: {
          name: "should not appear in login",
          email: "raw email error",
          password: "raw password error",
        },
      }),
      "login",
    );
    expect(login422).toEqual({
      message: "Verifique os campos destacados.",
      isRetryable: false,
      fieldErrors: {
        email: "Informe um e-mail válido.",
        password: "Informe sua senha.",
      },
    });
    expect("name" in login422.fieldErrors).toBe(false);

    expect(
      mapAuthSubmitError(new ApiError({ status: 401, title: "Raw", detail: "Raw" }), "register"),
    ).toEqual({
      message: "Não foi possível concluir a operação. Tente novamente.",
      isRetryable: false,
      fieldErrors: {},
    });

    expect(
      mapAuthSubmitError(new ApiError({ status: 409, title: "Raw", detail: "Raw" }), "login"),
    ).toEqual({
      message: "Não foi possível concluir a operação. Tente novamente.",
      isRetryable: false,
      fieldErrors: {},
    });
  });

  it("handles 429 fallback without valid retryAfterSeconds and unknown errors safely", () => {
    for (const retryAfterSeconds of [undefined, 0, -5, 1.5]) {
      expect(
        mapAuthSubmitError(
          new ApiError({
            status: 429,
            title: "Too Many",
            detail: "Rate limit exceeded",
            retryAfterSeconds,
          }),
          "login",
        ),
      ).toEqual({
        message: "Muitas tentativas. Aguarde alguns instantes e tente novamente.",
        isRetryable: false,
        fieldErrors: {},
      });
    }

    const unknownFeedback = mapAuthSubmitError(new Error("secret internal failure"), "register");
    expect(unknownFeedback).toEqual({
      message: "Não foi possível concluir a operação. Tente novamente.",
      isRetryable: true,
      fieldErrors: {},
    });
    expect(unknownFeedback.message).not.toContain("secret internal failure");
  });

  it("extracts first Zod error per string field and ignores non-string paths", () => {
    const schema = z.object({
      email: z.string().min(5, "first email error").email("second email error"),
      password: z.string().min(8, "password too short"),
    });
    const parsed = schema.safeParse({ email: "a", password: "123" });
    expect(parsed.success).toBe(false);
    if (!parsed.success) {
      expect(extractZodFieldErrors(parsed.error)).toEqual({
        email: "first email error",
        password: "password too short",
      });
    }

    const nonStringPathError = new ZodError([
      {
        code: "custom",
        path: [],
        message: "root issue",
      },
      {
        code: "custom",
        path: [0],
        message: "numeric issue",
      },
    ]);
    expect(extractZodFieldErrors(nonStringPathError)).toEqual({});
  });
});
