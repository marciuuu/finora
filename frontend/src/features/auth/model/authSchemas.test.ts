import { describe, expect, it } from "vitest";
import {
  authResponseSchema,
  authUserSchema,
  loginFormSchema,
  registerFormSchema,
} from "./authSchemas";

describe("authSchemas (TDD)", () => {
  describe("loginFormSchema", () => {
    it("accepts valid email and password and normalizes email", () => {
      const result = loginFormSchema.safeParse({
        email: "  Lucas@Email.COM  ",
        password: "Password123",
      });

      expect(result.success).toBe(true);
      if (result.success) {
        expect(result.data).toEqual({
          email: "lucas@email.com",
          password: "Password123",
        });
      }
    });

    it("rejects empty or invalid email", () => {
      const emptyResult = loginFormSchema.safeParse({
        email: "   ",
        password: "Password123",
      });
      expect(emptyResult.success).toBe(false);

      const invalidResult = loginFormSchema.safeParse({
        email: "nao-e-email",
        password: "Password123",
      });
      expect(invalidResult.success).toBe(false);
    });

    it("rejects empty password", () => {
      const result = loginFormSchema.safeParse({
        email: "lucas@email.com",
        password: "",
      });

      expect(result.success).toBe(false);
    });

    it("enforces email maximum length boundary of 255 characters", () => {
      const domain = "@example.com";
      const maxValidEmail = `${"a".repeat(255 - domain.length)}${domain}`;
      const tooLongEmail = `${"a".repeat(256 - domain.length)}${domain}`;

      expect(maxValidEmail.length).toBe(255);
      expect(
        loginFormSchema.safeParse({ email: maxValidEmail, password: "Password123" }).success,
      ).toBe(true);
      expect(
        loginFormSchema.safeParse({ email: tooLongEmail, password: "Password123" }).success,
      ).toBe(false);
    });
  });

  describe("registerFormSchema", () => {
    it("accepts valid name, email, and password", () => {
      const result = registerFormSchema.safeParse({
        name: "  Lucas Silva  ",
        email: "  Lucas@Email.com ",
        password: "Password123",
      });

      expect(result.success).toBe(true);
      if (result.success) {
        expect(result.data).toEqual({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: "Password123",
        });
      }
    });

    it("enforces name boundaries (2..100 characters after trim) and rejects whitespace-only", () => {
      expect(
        registerFormSchema.safeParse({
          name: "Li",
          email: "lucas@email.com",
          password: "Password123",
        }).success,
      ).toBe(true);

      expect(
        registerFormSchema.safeParse({
          name: "A".repeat(100),
          email: "lucas@email.com",
          password: "Password123",
        }).success,
      ).toBe(true);

      expect(
        registerFormSchema.safeParse({
          name: "   ",
          email: "lucas@email.com",
          password: "Password123",
        }).success,
      ).toBe(false);

      expect(
        registerFormSchema.safeParse({
          name: "  A  ",
          email: "lucas@email.com",
          password: "Password123",
        }).success,
      ).toBe(false);

      expect(
        registerFormSchema.safeParse({
          name: "A".repeat(101),
          email: "lucas@email.com",
          password: "Password123",
        }).success,
      ).toBe(false);
    });

    it("enforces password length boundaries (8..128) and letter+digit rule", () => {
      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: "Abcdef12",
        }).success,
      ).toBe(true);

      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: `${"a".repeat(127)}1`,
        }).success,
      ).toBe(true);

      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: `${"a".repeat(128)}1`,
        }).success,
      ).toBe(false);

      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: "Pass1",
        }).success,
      ).toBe(false);

      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: "PasswordOnly",
        }).success,
      ).toBe(false);

      expect(
        registerFormSchema.safeParse({
          name: "Lucas Silva",
          email: "lucas@email.com",
          password: "12345678",
        }).success,
      ).toBe(false);
    });
  });

  describe("authUserSchema & authResponseSchema", () => {
    it("validates a complete auth response contract", () => {
      const payload = {
        accessToken: "jwt-access-token",
        expiresIn: 900,
        user: {
          id: "550e8400-e29b-41d4-a716-446655440000",
          name: "Lucas Silva",
          email: "lucas@email.com",
        },
      };

      const parsed = authResponseSchema.safeParse(payload);
      expect(parsed.success).toBe(true);
      expect(authUserSchema.safeParse(payload.user).success).toBe(true);
    });

    it("rejects auth response missing accessToken, non-positive/non-integer expiresIn, or invalid user", () => {
      expect(
        authResponseSchema.safeParse({
          accessToken: "",
          expiresIn: 900,
          user: { id: "1", name: "Lucas", email: "invalid" },
        }).success,
      ).toBe(false);

      expect(
        authResponseSchema.safeParse({
          accessToken: "valid-token",
          expiresIn: 0,
          user: { id: "1", name: "Lucas", email: "lucas@email.com" },
        }).success,
      ).toBe(false);

      expect(
        authResponseSchema.safeParse({
          accessToken: "valid-token",
          expiresIn: -60,
          user: { id: "1", name: "Lucas", email: "lucas@email.com" },
        }).success,
      ).toBe(false);

      expect(
        authResponseSchema.safeParse({
          accessToken: "valid-token",
          expiresIn: 12.5,
          user: { id: "1", name: "Lucas", email: "lucas@email.com" },
        }).success,
      ).toBe(false);

      expect(
        authUserSchema.safeParse({ id: "", name: "Lucas", email: "lucas@email.com" }).success,
      ).toBe(false);
      expect(
        authUserSchema.safeParse({ id: "1", name: "", email: "lucas@email.com" }).success,
      ).toBe(false);
    });
  });
});
