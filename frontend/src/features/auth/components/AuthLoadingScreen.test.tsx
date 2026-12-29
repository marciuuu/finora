import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { axe } from "vitest-axe";
import { AuthLoadingScreen } from "./AuthLoadingScreen";

describe("AuthLoadingScreen", () => {
  it("renders accessible status region with default message and passes axe", async () => {
    const { container } = render(<AuthLoadingScreen />);

    const status = screen.getByRole("status");
    expect(status).toHaveAttribute("aria-busy", "true");
    expect(screen.getByText("Finora")).toBeInTheDocument();
    expect(screen.getByText("Verificando sua sessão...")).toBeInTheDocument();

    expect(await axe(container)).toHaveNoViolations();
  });

  it("supports a custom status message and passes axe", async () => {
    const { container } = render(
      <AuthLoadingScreen message="Preparando seu painel..." />,
    );

    expect(screen.getByText("Preparando seu painel...")).toBeInTheDocument();
    expect(await axe(container)).toHaveNoViolations();
  });
});
