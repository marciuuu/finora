import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import type { TransactionResponse } from "../model/transactionSchemas";
import { DeleteConfirmDialog } from "./DeleteConfirmDialog";

const SAMPLE_TX: TransactionResponse = {
  id: "550e8400-e29b-41d4-a716-446655440099",
  type: "EXPENSE",
  amount: "45.90",
  currency: "BRL",
  category: {
    id: "550e8400-e29b-41d4-a716-446655440001",
    name: "Alimentação",
    iconKey: "utensils",
  },
  occurredAt: "2026-04-12",
  description: "Almoço",
  createdAt: "2026-04-12T15:30:00Z",
  updatedAt: "2026-04-12T15:30:00Z",
};

describe("DeleteConfirmDialog", () => {
  it("renders alertdialog with initial focus on Cancelar, invokes callbacks, and passes axe", async () => {
    const user = userEvent.setup();
    const onCancel = vi.fn();
    const onConfirm = vi.fn();

    const { container } = render(
      <DeleteConfirmDialog
        open
        transaction={SAMPLE_TX}
        isDeleting={false}
        onCancel={onCancel}
        onConfirm={onConfirm}
      />,
    );

    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Excluir lançamento?" }),
    ).toBeInTheDocument();
    expect(screen.getByText(/Almoço/)).toBeInTheDocument();

    const cancelButton = screen.getByRole("button", { name: "Cancelar" });
    expect(cancelButton).toHaveFocus();

    await user.click(cancelButton);
    expect(onCancel).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole("button", { name: "Excluir" }));
    expect(onConfirm).toHaveBeenCalledTimes(1);

    expect(await axe(container)).toHaveNoViolations();
  });

  it("shows loading state and inline error alert without closing while deleting", async () => {
    const user = userEvent.setup();
    const onCancel = vi.fn();
    const onConfirm = vi.fn();

    const { container } = render(
      <DeleteConfirmDialog
        open
        transaction={SAMPLE_TX}
        isDeleting
        errorMessage="Não foi possível excluir o lançamento. Tente novamente."
        onCancel={onCancel}
        onConfirm={onConfirm}
      />,
    );

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Não foi possível excluir o lançamento. Tente novamente.",
    );
    expect(screen.getByRole("button", { name: "Excluindo..." })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Cancelar" })).toBeDisabled();

    await user.keyboard("{Escape}");
    expect(onCancel).not.toHaveBeenCalled();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("formats income without description using category fallback, blocks backdrop close, enforces >= 48dp targets, and renders nothing when closed", async () => {
    const user = userEvent.setup();
    const onCancel = vi.fn();
    const incomeWithoutDescription: TransactionResponse = {
      ...SAMPLE_TX,
      type: "INCOME",
      amount: "3200.00",
      category: {
        id: "550e8400-e29b-41d4-a716-446655440007",
        name: "Salário/Renda",
        iconKey: "wallet",
      },
      description: null,
    };

    const { container, rerender } = render(
      <DeleteConfirmDialog
        open
        transaction={incomeWithoutDescription}
        isDeleting={false}
        onCancel={onCancel}
        onConfirm={vi.fn()}
      />,
    );

    expect(
      screen.getByText(/Salário\/Renda \(\+ R\$\s*3\.200,00\)/),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Cancelar" }).className).toContain(
      "min-h-12",
    );
    expect(screen.getByRole("button", { name: "Excluir" }).className).toContain(
      "min-h-12",
    );

    await user.click(screen.getByRole("presentation"));
    expect(onCancel).not.toHaveBeenCalled();
    expect(await axe(container)).toHaveNoViolations();

    rerender(
      <DeleteConfirmDialog
        open={false}
        transaction={incomeWithoutDescription}
        isDeleting={false}
        onCancel={onCancel}
        onConfirm={vi.fn()}
      />,
    );
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });
});
