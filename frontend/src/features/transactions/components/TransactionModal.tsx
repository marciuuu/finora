import {
  useCallback,
  useEffect,
  useId,
  useRef,
  useState,
  type RefObject,
  type SyntheticEvent,
} from "react";
import { AlertCircle, ArrowDown, ArrowUp } from "lucide-react";
import { Alert, Button, Dialog, Input } from "../../../shared/components";
import type { CategoriesApi } from "../api/categoriesApi";
import type { TransactionsApi } from "../api/transactionsApi";
import { useCategories, type CategoriesLoadStatus } from "../hooks/useCategories";
import {
  useCreateTransaction,
  type TransactionSubmitError,
} from "../hooks/useCreateTransaction";
import { useTransactionDraft } from "../hooks/useTransactionDraft";
import {
  createTransactionFormSchema,
  extractTransactionFieldErrors,
  getTodaySaoPauloDate,
  type CategoryItem,
  type TransactionResponse,
  type TransactionType,
} from "../model/transactionSchemas";
import { DiscardDraftDialog } from "./DiscardDraftDialog";

export interface TransactionModalProps {
  open: boolean;
  initialType?: TransactionType;
  todayDate?: string;
  categoriesApi?: CategoriesApi;
  transactionsApi?: TransactionsApi;
  generateIdempotencyKey?: () => string;
  onClose: () => void;
  onSuccess: (transaction: TransactionResponse) => void;
}

interface TransactionTypeSelectorProps {
  value: TransactionType;
  disabled: boolean;
  onChange: (nextType: TransactionType) => void;
}

function TransactionTypeSelector({
  value,
  disabled,
  onChange,
}: TransactionTypeSelectorProps) {
  const options: ReadonlyArray<{ type: TransactionType; label: string; symbol: string }> = [
    { type: "EXPENSE", label: "Despesa", symbol: "-" },
    { type: "INCOME", label: "Receita", symbol: "+" },
  ];

  return (
    <div role="radiogroup" aria-label="Tipo de movimentação" className="grid grid-cols-2 gap-2">
      {options.map((option) => {
        const isSelected = value === option.type;
        const Icon = option.type === "EXPENSE" ? ArrowUp : ArrowDown;
        const styleClass = isSelected
          ? "bg-primary text-text-on-primary"
          : "bg-surface-subtle text-primary hover:bg-border-subtle";

        return (
          <button
            key={option.type}
            type="button"
            role="radio"
            aria-checked={isSelected}
            disabled={disabled}
            onClick={() => {
              onChange(option.type);
            }}
            className={[
              "inline-flex min-h-12 min-w-12 items-center justify-center gap-2 rounded-lg px-4 py-3 text-body-sm font-semibold transition-colors",
              "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
              "cursor-pointer disabled:cursor-not-allowed disabled:opacity-60",
              styleClass,
            ].join(" ")}
          >
            <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>
              {option.symbol} {option.label}
            </span>
          </button>
        );
      })}
    </div>
  );
}

interface CategorySelectFieldProps {
  selectRef: RefObject<HTMLSelectElement | null>;
  value: string;
  items: CategoryItem[];
  status: CategoriesLoadStatus;
  disabled: boolean;
  error?: string;
  onChange: (categoryId: string) => void;
  onRetry: () => void;
}

function CategorySelectField({
  selectRef,
  value,
  items,
  status,
  disabled,
  error,
  onChange,
  onRetry,
}: CategorySelectFieldProps) {
  const selectId = useId();
  const errorId = `${selectId}-error`;
  const borderClass = error ? "border-2 border-expense" : "border border-border-control";
  const isLoading = status === "loading";

  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={selectId} className="text-body-sm font-medium text-text-primary">
        Categoria
      </label>

      <select
        ref={selectRef}
        id={selectId}
        name="categoryId"
        value={value}
        disabled={disabled || isLoading}
        aria-invalid={error ? "true" : undefined}
        aria-describedby={error ? errorId : undefined}
        onChange={(event) => {
          onChange(event.target.value);
        }}
        className={[
          "min-h-12 w-full rounded-md bg-surface px-4 py-3 text-body text-text-primary",
          "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus-ring",
          "scroll-mt-20 scroll-mb-24 disabled:opacity-60",
          borderClass,
        ].join(" ")}
      >
        <option value="">
          {isLoading ? "Carregando categorias..." : "Selecione uma categoria"}
        </option>
        {items.map((category) => (
          <option key={category.id} value={category.id}>
            {category.name}
          </option>
        ))}
      </select>

      {status === "error" && (
        <Alert
          variant="error"
          action={
            <Button variant="secondary" onClick={onRetry}>
              Tentar novamente
            </Button>
          }
        >
          Não foi possível carregar as categorias.
        </Alert>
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
}

interface SubmitErrorAlertProps {
  error: TransactionSubmitError;
  isSubmitting: boolean;
  onRetry: () => void;
  onReview: () => void;
  onCancel: () => void;
}

function SubmitErrorAlert({
  error,
  isSubmitting,
  onRetry,
  onReview,
  onCancel,
}: SubmitErrorAlertProps) {
  if (!error.isRetryable) {
    return <Alert variant="error">{error.message}</Alert>;
  }

  return (
    <Alert
      variant="error"
      action={
        <>
          <Button variant="primary" disabled={isSubmitting} onClick={onRetry}>
            Tentar novamente
          </Button>
          <Button variant="secondary" disabled={isSubmitting} onClick={onReview}>
            Revisar dados
          </Button>
          <Button variant="ghost" disabled={isSubmitting} onClick={onCancel}>
            Cancelar
          </Button>
        </>
      }
    >
      {error.message}
    </Alert>
  );
}

export function TransactionModal({
  open,
  initialType = "EXPENSE",
  todayDate: explicitTodayDate,
  categoriesApi,
  transactionsApi,
  generateIdempotencyKey,
  onClose,
  onSuccess,
}: TransactionModalProps) {
  const todayDate = explicitTodayDate ?? getTodaySaoPauloDate();
  const { draft, isDirty, updateField, setType, resetDraft } = useTransactionDraft({
    initialType,
    todayDate,
  });
  const {
    status: categoriesStatus,
    items: categories,
    reload: reloadCategories,
  } = useCategories({
    type: draft.type,
    enabled: open,
    api: categoriesApi,
  });
  const { isSubmitting, submitError, submit, resetError, resetIntent } =
    useCreateTransaction({
      api: transactionsApi,
      generateIdempotencyKey,
    });

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [isDiscardDialogOpen, setIsDiscardDialogOpen] = useState(false);

  const amountRef = useRef<HTMLInputElement>(null);
  const categoryRef = useRef<HTMLSelectElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const descriptionRef = useRef<HTMLInputElement>(null);

  function focusFirstInvalidField(errors: Readonly<Record<string, string>>): void {
    if (errors.amount) {
      amountRef.current?.focus();
    } else if (errors.categoryId) {
      categoryRef.current?.focus();
    } else if (errors.occurredAt) {
      dateRef.current?.focus();
    } else if (errors.description) {
      descriptionRef.current?.focus();
    }
  }

  useEffect(() => {
    if (submitError && Object.keys(submitError.fieldErrors).length > 0) {
      setFieldErrors(submitError.fieldErrors);
      focusFirstInvalidField(submitError.fieldErrors);
    }
  }, [submitError]);

  const requestCloseRef = useRef<() => void>(() => undefined);

  function handleRequestClose(): void {
    if (isSubmitting || isDiscardDialogOpen) {
      return;
    }
    if (isDirty) {
      setIsDiscardDialogOpen(true);
      return;
    }
    setFieldErrors({});
    resetIntent();
    onClose();
  }

  useEffect(() => {
    requestCloseRef.current = handleRequestClose;
  });

  const stableRequestClose = useCallback(() => {
    requestCloseRef.current();
  }, []);

  function handleConfirmDiscard(): void {
    setIsDiscardDialogOpen(false);
    setFieldErrors({});
    resetDraft();
    resetIntent();
    onClose();
  }

  function handleReviewData(): void {
    resetError();
    amountRef.current?.focus();
  }

  async function executeSubmit(): Promise<void> {
    const schema = createTransactionFormSchema(todayDate);
    const parsed = schema.safeParse(draft);
    if (!parsed.success) {
      const nextErrors = extractTransactionFieldErrors(parsed.error);
      setFieldErrors(nextErrors);
      resetError();
      focusFirstInvalidField(nextErrors);
      return;
    }

    setFieldErrors({});
    const created = await submit(parsed.data);
    if (created) {
      resetDraft();
      setFieldErrors({});
      onSuccess(created);
    }
  }

  function handleFormSubmit(event: SyntheticEvent<HTMLFormElement>): void {
    event.preventDefault();
    void executeSubmit();
  }

  const modalTitle = draft.type === "EXPENSE" ? "Nova despesa" : "Nova receita";
  const submitLabel = draft.type === "EXPENSE" ? "Salvar despesa" : "Salvar receita";

  return (
    <>
      <Dialog
        open={open}
        title={modalTitle}
        closeOnBackdropClick={false}
        showCloseButton
        onRequestClose={stableRequestClose}
      >
        <form onSubmit={handleFormSubmit} noValidate className="space-y-4">
          <TransactionTypeSelector
            value={draft.type}
            disabled={isSubmitting}
            onChange={(nextType) => {
              setType(nextType);
              setFieldErrors((current) => {
                const next = { ...current };
                delete next.categoryId;
                return next;
              });
            }}
          />

          <Input
            ref={amountRef}
            label="Valor (R$)"
            name="amount"
            inputMode="decimal"
            placeholder="0,00"
            className="tabular-nums"
            value={draft.amount}
            onChange={(event) => {
              updateField("amount", event.target.value);
            }}
            error={fieldErrors.amount}
            disabled={isSubmitting}
          />

          <CategorySelectField
            selectRef={categoryRef}
            value={draft.categoryId}
            items={categories}
            status={categoriesStatus}
            disabled={isSubmitting}
            error={fieldErrors.categoryId}
            onChange={(categoryId) => {
              updateField("categoryId", categoryId);
            }}
            onRetry={reloadCategories}
          />

          <Input
            ref={dateRef}
            label="Data"
            name="occurredAt"
            type="date"
            max={todayDate}
            value={draft.occurredAt}
            onChange={(event) => {
              updateField("occurredAt", event.target.value);
            }}
            error={fieldErrors.occurredAt}
            disabled={isSubmitting}
          />

          <Input
            ref={descriptionRef}
            label="Descrição (opcional)"
            name="description"
            type="text"
            value={draft.description}
            onChange={(event) => {
              updateField("description", event.target.value);
            }}
            error={fieldErrors.description}
            disabled={isSubmitting}
          />

          {submitError && (
            <SubmitErrorAlert
              error={submitError}
              isSubmitting={isSubmitting}
              onRetry={() => {
                void executeSubmit();
              }}
              onReview={handleReviewData}
              onCancel={handleRequestClose}
            />
          )}

          <div className="flex flex-col gap-2 pt-2">
            <Button
              type="submit"
              variant="primary"
              fullWidth
              isLoading={isSubmitting}
              loadingText="Salvando..."
            >
              {submitLabel}
            </Button>
            <Button
              variant="secondary"
              fullWidth
              disabled={isSubmitting}
              onClick={handleRequestClose}
            >
              Cancelar
            </Button>
          </div>
        </form>
      </Dialog>

      <DiscardDraftDialog
        open={isDiscardDialogOpen}
        onContinueEditing={() => {
          setIsDiscardDialogOpen(false);
        }}
        onConfirmDiscard={handleConfirmDiscard}
      />
    </>
  );
}
