import { useState } from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { Alert, Button, Dialog, Input } from "./index";

describe("Accessible base UI components", () => {
  it("renders Button with loading state and passes axe", async () => {
    const { container } = render(
      <div>
        <Button variant="primary">Adicionar despesa</Button>
        <Button variant="secondary" isLoading loadingText="Salvando...">
          Salvar
        </Button>
      </div>,
    );

    const primaryButton = screen.getByRole("button", { name: "Adicionar despesa" });
    expect(primaryButton).toBeEnabled();

    const loadingButton = screen.getByRole("button", { name: "Salvando..." });
    expect(loadingButton).toBeDisabled();
    expect(loadingButton).toHaveAttribute("aria-busy", "true");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders Input with accessible label, helper text, error binding, and passes axe", async () => {
    const { container } = render(
      <Input
        label="Valor (R$)"
        helperText="Use vírgula ou ponto para centavos."
        error="Informe um valor maior que zero."
        defaultValue="0"
      />,
    );

    const input = screen.getByLabelText("Valor (R$)");
    expect(input).toHaveAttribute("aria-invalid", "true");
    expect(input).toHaveAccessibleDescription(
      "Use vírgula ou ponto para centavos. Informe um valor maior que zero.",
    );
    expect(screen.getByRole("alert")).toHaveTextContent("Informe um valor maior que zero.");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders Alert variants with semantic roles and passes axe", async () => {
    const onRetry = vi.fn();
    const user = userEvent.setup();

    const { container } = render(
      <div className="space-y-3">
        <Alert
          variant="error"
          title="Falha de conexão"
          action={
            <Button variant="secondary" onClick={onRetry}>
              Tentar novamente
            </Button>
          }
        >
          Não foi possível salvar agora.
        </Alert>
        <Alert variant="success">Despesa salva</Alert>
      </div>,
    );

    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível salvar agora.");
    expect(screen.getByRole("status")).toHaveTextContent("Despesa salva");

    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(onRetry).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("blocks backdrop close by default in Dialog, supports Escape, and passes axe", async () => {
    const onRequestClose = vi.fn();
    const user = userEvent.setup();

    const { container } = render(
      <Dialog
        open
        title="Registrar despesa"
        description="Preencha os dados da movimentação."
        onRequestClose={onRequestClose}
      >
        <Input label="Descrição (opcional)" />
      </Dialog>,
    );

    const dialog = screen.getByRole("dialog", { name: "Registrar despesa" });
    expect(dialog).toHaveAttribute("aria-modal", "true");

    // Backdrop click must NOT close the dialog by default
    const backdrop = dialog.parentElement;
    if (backdrop) {
      await user.click(backdrop);
    }
    expect(onRequestClose).not.toHaveBeenCalled();

    // Pressing Escape requests close
    await user.keyboard("{Escape}");
    expect(onRequestClose).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("traps focus inside Dialog including when focus escapes outside, and restores focus on close", async () => {
    const user = userEvent.setup();

    function DialogHarness() {
      const [open, setOpen] = useState(false);
      return (
        <div>
          <Button onClick={() => { setOpen(true); }}>Abrir modal</Button>
          <Button>Botão de fundo</Button>
          <Dialog
            open={open}
            title="Confirmar ação"
            onRequestClose={() => { setOpen(false); }}
          >
            <Input label="Valor (R$)" />
            <Button onClick={() => { setOpen(false); }}>Confirmar</Button>
          </Dialog>
        </div>
      );
    }

    render(<DialogHarness />);

    const triggerButton = screen.getByRole("button", { name: "Abrir modal" });
    const backgroundButton = screen.getByRole("button", { name: "Botão de fundo" });

    triggerButton.focus();
    await user.click(triggerButton);

    const closeButton = screen.getByRole("button", { name: "Fechar" });
    const input = screen.getByLabelText("Valor (R$)");
    const confirmButton = screen.getByRole("button", { name: "Confirmar" });

    expect(closeButton).toHaveFocus();

    // Forward Tab cycle wraps inside the dialog
    await user.tab();
    expect(input).toHaveFocus();
    await user.tab();
    expect(confirmButton).toHaveFocus();
    await user.tab();
    expect(closeButton).toHaveFocus();

    // Backward Shift+Tab wraps to the last element inside the dialog
    await user.tab({ shift: true });
    expect(confirmButton).toHaveFocus();

    // If focus moves outside the dialog, Tab pulls focus back inside
    backgroundButton.focus();
    expect(backgroundButton).toHaveFocus();
    await user.tab();
    expect(closeButton).toHaveFocus();

    // Closing restores focus to the trigger button
    await user.keyboard("{Escape}");
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(triggerButton).toHaveFocus();
  });

  it("enforces Button defaults, touch target classes, disabled/loading click guards, and all variants", async () => {
    const onClick = vi.fn();
    const user = userEvent.setup();

    const { container } = render(
      <div>
        <Button onClick={onClick}>Padrão</Button>
        <Button variant="danger" fullWidth onClick={onClick}>
          Excluir
        </Button>
        <Button variant="ghost" disabled onClick={onClick}>
          Desabilitado
        </Button>
        <Button isLoading onClick={onClick}>
          Enviar
        </Button>
      </div>,
    );

    const defaultBtn = screen.getByRole("button", { name: "Padrão" });
    expect(defaultBtn).toHaveAttribute("type", "button");
    expect(defaultBtn.className).toContain("min-h-12");
    expect(defaultBtn.className).toContain("min-w-12");

    const dangerBtn = screen.getByRole("button", { name: "Excluir" });
    expect(dangerBtn.className).toContain("w-full");

    const disabledBtn = screen.getByRole("button", { name: "Desabilitado" });
    const loadingBtn = screen.getByRole("button", { name: "Carregando..." });

    await user.click(disabledBtn);
    await user.click(loadingBtn);
    expect(onClick).not.toHaveBeenCalled();

    await user.click(defaultBtn);
    expect(onClick).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("omits aria-invalid and aria-describedby on clean Input and binds only helperText when no error", async () => {
    const { container } = render(
      <div>
        <Input label="Descrição" />
        <Input label="Data" helperText="Formato DD/MM/AAAA." />
      </div>,
    );

    const cleanInput = screen.getByLabelText("Descrição");
    expect(cleanInput).not.toHaveAttribute("aria-invalid");
    expect(cleanInput).not.toHaveAttribute("aria-describedby");
    expect(cleanInput.className).toContain("min-h-12");
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();

    const helperInput = screen.getByLabelText("Data");
    expect(helperInput).not.toHaveAttribute("aria-invalid");
    expect(helperInput).toHaveAccessibleDescription("Formato DD/MM/AAAA.");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("renders Alert warning and info variants with polite status live region and passes axe", async () => {
    const { container } = render(
      <div className="space-y-3">
        <Alert variant="warning" title="Atenção">
          Rascunho recuperado automaticamente.
        </Alert>
        <Alert variant="info">Nenhum lançamento encontrado no período.</Alert>
      </div>,
    );

    const statuses = screen.getAllByRole("status");
    expect(statuses).toHaveLength(2);
    for (const status of statuses) {
      expect(status).toHaveAttribute("aria-live", "polite");
    }

    expect(await axe(container)).toHaveNoViolations();
  });

  it("supports closed Dialog, opt-in backdrop close, alertdialog without close button, and empty-focusable panel", async () => {
    const onRequestClose = vi.fn();
    const user = userEvent.setup();

    const { rerender, container } = render(
      <Dialog open={false} title="Oculto" onRequestClose={onRequestClose}>
        <p>Conteúdo oculto</p>
      </Dialog>,
    );
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();

    rerender(
      <Dialog
        open
        role="alertdialog"
        title="Descartar o preenchimento?"
        description="Os dados informados serão perdidos."
        closeOnBackdropClick
        showCloseButton={false}
        onRequestClose={onRequestClose}
      >
        <p>Sem elementos focáveis.</p>
      </Dialog>,
    );

    const alertDialog = screen.getByRole("alertdialog", {
      name: "Descartar o preenchimento?",
    });
    expect(alertDialog).toHaveAccessibleDescription("Os dados informados serão perdidos.");
    expect(screen.queryByRole("button", { name: "Fechar" })).not.toBeInTheDocument();
    expect(alertDialog).toHaveFocus();

    // Pressing Tab with zero focusable children keeps focus on the panel without throwing
    await user.tab();
    expect(alertDialog).toHaveFocus();

    // Clicking inside the dialog panel does not trigger backdrop close
    await user.click(screen.getByText("Sem elementos focáveis."));
    expect(onRequestClose).not.toHaveBeenCalled();

    // Clicking backdrop when closeOnBackdropClick is enabled requests close
    const backdrop = alertDialog.parentElement;
    expect(backdrop).not.toBeNull();
    if (backdrop) {
      await user.click(backdrop);
    }
    expect(onRequestClose).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });
});
