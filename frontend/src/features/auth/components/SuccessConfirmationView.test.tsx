import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { SuccessConfirmationView } from "./SuccessConfirmationView";

describe("SuccessConfirmationView", () => {
  it("renders confirmation heading, high-contrast CTA >= 48dp, navigates to /dashboard, and passes axe", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter initialEntries={["/register"]}>
        <Routes>
          <Route path="/register" element={<SuccessConfirmationView />} />
          <Route path="/dashboard" element={<h1>Painel financeiro</h1>} />
        </Routes>
      </MemoryRouter>,
    );

    expect(
      screen.getByRole("heading", { name: "Conta criada com sucesso" }),
    ).toBeInTheDocument();

    const ctaButton = screen.getByRole("button", { name: /Ir para o painel/i });
    expect(ctaButton.className).toContain("min-h-12");

    expect(await axe(container)).toHaveNoViolations();

    await user.click(ctaButton);

    await waitFor(() => {
      expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    });
  });

  it("invokes custom onAction callback when provided", async () => {
    const user = userEvent.setup();
    const onAction = vi.fn();

    render(
      <MemoryRouter>
        <SuccessConfirmationView onAction={onAction} actionLabel="Continuar" />
      </MemoryRouter>,
    );

    await user.click(screen.getByRole("button", { name: /Continuar/i }));
    expect(onAction).toHaveBeenCalledTimes(1);
  });
});
