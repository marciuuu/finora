import type { ReactNode } from "react";
import { AlertTriangle, CheckCircle2, Info } from "lucide-react";

export type AlertVariant = "error" | "success" | "warning" | "info";

export interface AlertProps {
  variant: AlertVariant;
  title?: string;
  children: ReactNode;
  action?: ReactNode;
  className?: string;
}

const VARIANT_STYLES: Record<AlertVariant, string> = {
  error: "bg-surface-danger text-expense border-expense",
  success: "bg-surface-subtle text-income border-income",
  warning: "bg-surface-warning text-warning border-warning",
  info: "bg-surface-subtle text-text-primary border-border-subtle",
};

function AlertIcon({ variant }: { variant: AlertVariant }) {
  if (variant === "success") {
    return <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />;
  }
  if (variant === "info") {
    return <Info className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />;
  }
  return <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />;
}

export function Alert({
  variant,
  title,
  children,
  action,
  className = "",
}: AlertProps) {
  const isAssertive = variant === "error";

  return (
    <div
      role={isAssertive ? "alert" : "status"}
      aria-live={isAssertive ? "assertive" : "polite"}
      className={[
        "flex flex-col gap-3 rounded-lg border p-4 text-body-sm",
        VARIANT_STYLES[variant],
        className,
      ]
        .filter(Boolean)
        .join(" ")}
    >
      <div className="flex items-start gap-2.5">
        <AlertIcon variant={variant} />
        <div className="min-w-0 flex-1 space-y-1">
          {title && <p className="font-semibold">{title}</p>}
          <div>{children}</div>
        </div>
      </div>
      {action && <div className="flex flex-wrap gap-2">{action}</div>}
    </div>
  );
}
