import { z } from "zod";

const PASSWORD_RULE_MESSAGE = "A senha deve ter no mínimo 8 caracteres, com letra e número.";

const normalizedEmailSchema = z
  .string()
  .trim()
  .min(1, "Informe seu e-mail.")
  .max(255, "O e-mail deve ter no máximo 255 caracteres.")
  .email("Informe um e-mail válido.")
  .transform((value) => value.toLowerCase());

export const loginFormSchema = z.object({
  email: normalizedEmailSchema,
  password: z.string().min(1, "Informe sua senha."),
});

export type LoginFormValues = z.infer<typeof loginFormSchema>;

export const registerFormSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, "Informe seu nome completo (mínimo de 2 caracteres).")
    .max(100, "O nome deve ter no máximo 100 caracteres."),
  email: normalizedEmailSchema,
  password: z
    .string()
    .min(8, PASSWORD_RULE_MESSAGE)
    .max(128, "A senha deve ter no máximo 128 caracteres.")
    .refine(
      (value) => /[A-Za-z]/.test(value) && /\d/.test(value),
      PASSWORD_RULE_MESSAGE,
    ),
});

export type RegisterFormValues = z.infer<typeof registerFormSchema>;

export const authUserSchema = z.object({
  id: z.string().min(1),
  name: z.string().min(1),
  email: z.string().email(),
});

export type AuthUser = z.infer<typeof authUserSchema>;

export const authResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int().positive(),
  user: authUserSchema,
});

export type AuthResponse = z.infer<typeof authResponseSchema>;
