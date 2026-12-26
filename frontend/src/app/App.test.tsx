import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { AppLayout } from "./AppLayout";
import { AppRoutes } from "./AppRouter";
import { ErrorBoundary } from "./ErrorBoundary";

function CrashComponent(): never {
  throw new Error("Simulated render crash");
}

describe("App shell, layout, routing, and ErrorBoundary", () => {
  it("navigates between Início and Movimentações and passes axe", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter initialEntries={["/"]}>
        <AppRoutes />
      </MemoryRouter>,
    );

    expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    const transactionsLinks = screen.getAllByRole("link", { name: "Movimentações" });
    const firstLink = transactionsLinks[0];
    expect(firstLink).toBeDefined();
    if (firstLink) {
      await user.click(firstLink);
    }

    expect(screen.getByRole("heading", { name: "Movimentações" })).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders user greeting and accessible logout button in AppLayout", async () => {
    const onLogout = vi.fn();
    const user = userEvent.setup();

    const { container } = render(
      <MemoryRouter>
        <AppLayout userName="Lucas" onLogout={onLogout}>
          <h1>Conteúdo</h1>
        </AppLayout>
      </MemoryRouter>,
    );

    expect(screen.getByText("Olá, Lucas")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Sair" }));
    expect(onLogout).toHaveBeenCalledTimes(1);
    expect(await axe(container)).toHaveNoViolations();
  });

  it("catches render errors in ErrorBoundary without exposing stack traces, passes axe, and recovers on retry", async () => {
    const consoleErrorSpy = vi.spyOn(console, "error").mockImplementation(() => undefined);
    const onReset = vi.fn();
    const user = userEvent.setup();

    let shouldCrash = true;
    function FlakyComponent() {
      if (shouldCrash) {
        return <CrashComponent />;
      }
      return <h1>Tela recuperada</h1>;
    }

    const { container } = render(
      <ErrorBoundary onReset={onReset}>
        <FlakyComponent />
      </ErrorBoundary>,
    );

    expect(screen.getByRole("alert")).toHaveTextContent("Algo deu errado");
    expect(screen.queryByText(/Simulated render crash/)).not.toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    shouldCrash = false;
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    expect(onReset).toHaveBeenCalledTimes(1);
    expect(screen.getByRole("heading", { name: "Tela recuperada" })).toBeInTheDocument();

    consoleErrorSpy.mockRestore();
  });

  it("redirects unknown routes to / and exposes accessible skip link and navigation landmarks", async () => {
    const { container } = render(
      <MemoryRouter initialEntries={["/rota-desconhecida"]}>
        <AppRoutes />
      </MemoryRouter>,
    );

    expect(screen.getByRole("heading", { name: "Painel financeiro" })).toBeInTheDocument();

    const skipLink = screen.getByRole("link", { name: "Pular para o conteúdo principal" });
    expect(skipLink).toHaveAttribute("href", "#main-content");
    expect(screen.getByRole("main")).toHaveAttribute("id", "main-content");
    expect(screen.getByRole("navigation", { name: "Navegação principal" })).toBeInTheDocument();
    expect(screen.getByRole("navigation", { name: "Navegação inferior" })).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });
});
