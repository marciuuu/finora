import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { axe } from "vitest-axe";
import { DiscardDraftDialog } from "./DiscardDraftDialog";

describe("DiscardDraftDialog", () => {
  it("renders alertdialog with initial focus on Continuar preenchendo and passes axe", async () => {
    const onContinueEditing = vi.fn();
    const onConfirmDiscard = vi.fn();

    const { container } = render(
      <DiscardDraftDialog
        open
        onContinueEditing={onContinueEditing}
        onConfirmDiscard={onConfirmDiscard}
      />,
    );

    const dialog = screen.getByRole("alertdialog", {
      name: "Descartar o preenchimento?",
    });
    expect(dialog).toBeInTheDocument();
    expect(screen.getByText("Os dados preenchidos serão perdidos.")).toBeInTheDocument();

    const continueButton = screen.getByRole("button", {
      name: "Continuar preenchendo",
    });
    expect(continueButton).toHaveFocus();
    expect(continueButton.className).toContain("min-h-12");

    const discardButton = screen.getByRole("button", { name: "Descartar" });
    expect(discardButton.className).toContain("min-h-12");

    expect(await axe(container)).toHaveNoViolations();
  });

  it("triggers callbacks on Continue, Discard, and Escape while ignoring backdrop click", async () => {
    const user = userEvent.setup();
    const onContinueEditing = vi.fn();
    const onConfirmDiscard = vi.fn();

    render(
      <DiscardDraftDialog
        open
        onContinueEditing={onContinueEditing}
        onConfirmDiscard={onConfirmDiscard}
      />,
    );

    const backdrop = screen.getByRole("presentation");
    await user.click(backdrop);
    expect(onContinueEditing).not.toHaveBeenCalled();
    expect(onConfirmDiscard).not.toHaveBeenCalled();

    await user.keyboard("{Escape}");
    expect(onContinueEditing).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole("button", { name: "Descartar" }));
    expect(onConfirmDiscard).toHaveBeenCalledTimes(1);
  });
});
