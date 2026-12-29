import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";
import { axe } from "vitest-axe";
import { LandingPage } from "./LandingPage";

describe("LandingPage", () => {
  it("renders navbar links, hero CTAs >= 48dp, horizontal BRL preview, Recursos, Segurança, and Cenários passing axe", async () => {
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    expect(
      screen.getByRole("heading", { name: "Seu dinheiro, finalmente organizado." }),
    ).toBeInTheDocument();

    const featuresAnchor = screen.getByRole("link", { name: "Recursos" });
    const securityAnchor = screen.getByRole("link", { name: "Segurança" });
    const loginLink = screen.getByRole("link", { name: "Entrar" });
    const registerHeaderLink = screen.getByRole("link", { name: "Criar conta" });
    const startNowLink = screen.getByRole("link", { name: /Começar agora/i });
    const alreadyHaveAccountLink = screen.getByRole("link", { name: "Já tenho conta" });

    expect(featuresAnchor).toHaveAttribute("href", "#recursos");
    expect(securityAnchor).toHaveAttribute("href", "#seguranca");
    expect(loginLink).toHaveAttribute("href", "/login");
    expect(registerHeaderLink).toHaveAttribute("href", "/register");
    expect(startNowLink).toHaveAttribute("href", "/register");
    expect(alreadyHaveAccountLink).toHaveAttribute("href", "/login");

    expect(featuresAnchor.className).toContain("min-h-12");
    expect(securityAnchor.className).toContain("min-h-12");
    expect(loginLink.className).toContain("min-h-12");
    expect(registerHeaderLink.className).toContain("min-h-12");
    expect(startNowLink.className).toContain("min-h-12");
    expect(alreadyHaveAccountLink.className).toContain("min-h-12");

    // Horizontal BRL preview card
    expect(screen.getByText(/R\$\s*4\.820,00/)).toBeInTheDocument();
    expect(screen.getByText(/\+\s*R\$\s*8\.500,00/)).toBeInTheDocument();
    expect(screen.getByText(/-\s*R\$\s*3\.680,00/)).toBeInTheDocument();
    expect(screen.getByText("Maior categoria: Moradia (52,7%)")).toBeInTheDocument();
    expect(screen.getByText("14 movimentações no mês")).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: /Distribuição de gastos \(Mês equilibrado\)/i }),
    ).toBeInTheDocument();

    // Recursos section
    expect(
      screen.getByRole("heading", { name: "Clareza financeira sem excesso de telas" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Saldo mensal imediato" })).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Gastos por categoria" })).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Filtros rápidos e busca" })).toBeInTheDocument();

    // Segurança section with local photo + floating badge + 3 real pillars
    expect(screen.getByRole("heading", { name: "Seguro em cada etapa" })).toBeInTheDocument();
    const securityImg = screen.getByRole("img", {
      name: /Pessoa utilizando o Finora com tranquilidade e segurança/i,
    });
    expect(securityImg).toHaveAttribute("src", "/images/landing-security.jpg");
    expect(screen.getByText("Sessão protegida 24/7")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Cookies HttpOnly e refresh rotativo" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Isolamento rigoroso por usuário" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Precisão financeira em centavos" }),
    ).toBeInTheDocument();

    // Cenários carousel section
    expect(
      screen.getByRole("heading", { name: "Feito para a sua rotina" }),
    ).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("switches preview scenarios between Mês equilibrado and Mês de viagem", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    const balancedButton = screen.getByRole("button", { name: "Mês equilibrado" });
    const travelButton = screen.getByRole("button", { name: "Mês de viagem" });
    expect(balancedButton).toHaveAttribute("aria-pressed", "true");
    expect(travelButton).toHaveAttribute("aria-pressed", "false");
    expect(balancedButton.className).toContain("min-h-12");
    expect(travelButton.className).toContain("min-h-12");

    await user.click(travelButton);
    expect(travelButton).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByText(/R\$\s*2\.150,00/)).toBeInTheDocument();
    expect(screen.getByText(/-\s*R\$\s*6\.350,00/)).toBeInTheDocument();
    expect(screen.getByText("Maior categoria: Lazer (41,2%)")).toBeInTheDocument();
    expect(screen.getByText("21 movimentações no mês")).toBeInTheDocument();
    expect(
      screen.getByRole("img", { name: /Distribuição de gastos \(Mês de viagem\)/i }),
    ).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("opens and closes feature detail drawer and handles security image fallback cleanly", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    const detailButton = screen.getByRole("button", { name: /Gráfico Donut interativo/i });
    expect(detailButton.className).toContain("min-h-12");

    await user.click(detailButton);
    expect(
      screen.getByRole("dialog", { name: "Gastos por categoria" }),
    ).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    await user.click(screen.getByRole("button", { name: "Fechar detalhes" }));
    expect(
      screen.queryByRole("dialog", { name: "Gastos por categoria" }),
    ).not.toBeInTheDocument();

    const securityImg = screen.getByRole("img", {
      name: /Pessoa utilizando o Finora com tranquilidade e segurança/i,
    });
    fireEvent.error(securityImg);
    expect(
      screen.queryByRole("img", {
        name: /Pessoa utilizando o Finora com tranquilidade e segurança/i,
      }),
    ).not.toBeInTheDocument();
    expect(screen.getByText("Sessão protegida 24/7")).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });

  it("navigates scenarios carousel with buttons >= 48dp and passes axe", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    const prevButton = screen.getByRole("button", { name: "Cenário anterior" });
    const nextButton = screen.getByRole("button", { name: "Próximo cenário" });

    expect(prevButton.className).toContain("min-h-12");
    expect(nextButton.className).toContain("min-h-12");
    expect(prevButton).toBeDisabled();
    expect(screen.getByText("1 de 5")).toBeInTheDocument();

    await user.click(nextButton);
    expect(prevButton).toBeEnabled();
    expect(screen.getByText("2 de 5")).toBeInTheDocument();

    await user.click(prevButton);
    expect(prevButton).toBeDisabled();
    expect(screen.getByText("1 de 5")).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("opens and closes the accessible mobile navigation menu", async () => {
    const user = userEvent.setup();
    const { container } = render(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    );

    const openButton = screen.getByRole("button", { name: "Abrir menu de navegação" });
    expect(openButton.className).toContain("min-h-12");
    expect(openButton).toHaveAttribute("aria-expanded", "false");

    await user.click(openButton);
    expect(screen.getByRole("dialog", { name: "Menu de navegação" })).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();

    await user.click(screen.getByRole("button", { name: "Fechar menu de navegação" }));
    expect(screen.queryByRole("dialog", { name: "Menu de navegação" })).not.toBeInTheDocument();
  });
});
