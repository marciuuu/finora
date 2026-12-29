import { forwardRef, type ReactNode } from "react";
import { Loader2 } from "lucide-react";
import { motion, type HTMLMotionProps } from "motion/react";

export type ButtonVariant = "primary" | "secondary" | "danger" | "ghost";

export interface ButtonProps
  extends Omit<HTMLMotionProps<"button">, "children"> {
  variant?: ButtonVariant;
  isLoading?: boolean;
  loadingText?: string;
  fullWidth?: boolean;
  children: ReactNode;
}

const VARIANT_CLASSES: Record<ButtonVariant, string> = {
  primary:
    "bg-primary-strong text-text-on-primary hover:bg-primary-hover disabled:opacity-60",
  secondary:
    "bg-surface text-text-primary border border-border-control hover:bg-surface-subtle disabled:opacity-60",
  danger:
    "bg-expense text-text-on-primary hover:bg-expense-strong disabled:opacity-60",
  ghost:
    "bg-transparent text-text-primary hover:bg-surface-subtle disabled:opacity-60",
};

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  {
    variant = "primary",
    isLoading = false,
    loadingText,
    fullWidth = false,
    disabled,
    type = "button",
    className = "",
    children,
    ...rest
  },
  ref,
) {
  const isDisabled = Boolean(disabled) || isLoading;
  const widthClass = fullWidth ? "w-full" : "";

  return (
    <motion.button
      ref={ref}
      type={type}
      disabled={isDisabled}
      aria-busy={isLoading ? "true" : undefined}
      whileTap={isDisabled || variant !== "primary" ? undefined : { scale: 0.98 }}
      transition={{ duration: 0.12 }}
      className={[
        "inline-flex min-h-12 min-w-12 items-center justify-center gap-2 rounded-full px-6 py-3 text-body font-semibold transition-colors",
        "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
        "scroll-mt-20 scroll-mb-24 cursor-pointer disabled:cursor-not-allowed",
        VARIANT_CLASSES[variant],
        widthClass,
        className,
      ]
        .filter(Boolean)
        .join(" ")}
      {...rest}
    >
      {isLoading ? (
        <>
          <Loader2 className="h-5 w-5 animate-spin shrink-0" aria-hidden="true" />
          <span>{loadingText ?? "Carregando..."}</span>
        </>
      ) : (
        children
      )}
    </motion.button>
  );
});
