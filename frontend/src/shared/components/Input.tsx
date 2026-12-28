import { forwardRef, useId, type InputHTMLAttributes } from "react";
import { AlertCircle } from "lucide-react";

export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  helperText?: string;
  error?: string;
}

export const Input = forwardRef<HTMLInputElement, InputProps>(function Input(
  { label, helperText, error, id, className = "", ...rest },
  ref,
) {
  const generatedId = useId();
  const inputId = id ?? generatedId;
  const helperId = `${inputId}-helper`;
  const errorId = `${inputId}-error`;

  const describedByIds = [
    helperText ? helperId : null,
    error ? errorId : null,
  ]
    .filter((value): value is string => value !== null)
    .join(" ");

  const borderClass = error
    ? "border-2 border-expense"
    : "border border-border-control";

  return (
    <div className="flex flex-col gap-1.5">
      <label
        htmlFor={inputId}
        className="text-body-sm font-medium text-text-primary"
      >
        {label}
      </label>

      <input
        ref={ref}
        id={inputId}
        aria-invalid={error ? "true" : undefined}
        aria-describedby={describedByIds || undefined}
        className={[
          "min-h-12 w-full rounded-md bg-surface px-4 py-3 text-body text-text-primary transition-colors",
          "placeholder:text-text-secondary hover:border-text-primary",
          "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
          "scroll-mt-20 scroll-mb-24 disabled:opacity-60",
          borderClass,
          className,
        ]
          .filter(Boolean)
          .join(" ")}
        {...rest}
      />

      {helperText && (
        <p id={helperId} className="text-body-sm text-text-secondary">
          {helperText}
        </p>
      )}

      {error && (
        <p
          id={errorId}
          role="alert"
          className="flex items-start gap-1.5 text-body-sm font-medium text-expense"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </p>
      )}
    </div>
  );
});
