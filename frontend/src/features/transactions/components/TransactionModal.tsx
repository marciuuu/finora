import {
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type RefObject,
  type SyntheticEvent,
} from "react";
import { AlertCircle, ArrowDown, ArrowUp } from "lucide-react";
import { Alert, Button, Dialog, Input } from "../../../shared/components";
import type { CategoriesApi } from "../api/categoriesApi";
import {
  transactionsApi as defaultTransactionsApi,
  type TransactionsApi,
} from "../api/transactionsApi";
import { useCategories, type CategoriesLoadStatus } from "../hooks/useCategories";
import {
  useCreateTransaction,
  type TransactionSubmitError,
} from "../hooks/useCreateTransaction";
import {
  useEditTransactionDraft,
  useTransactionDraft,
} from "../hooks/useTransactionDraft";
import { useUpdateTransaction } from "../hooks/useUpdateTransaction";
import { formatDecimalAmountForInput } from "../model/transactionHistoryModel";
import {
  createTransactionFormSchema,
  extractTransactionFieldErrors,
  getTodaySaoPauloDate,
  type CategoryItem,
  type TransactionDraft,
  type TransactionResponse,
  type TransactionType,
} from "../model/transactionSchemas";
import { DiscardDraftDialog } from "./DiscardDraftDialog";

export interface TransactionModalProps {
  open: boolean;
  initialType?: TransactionType;
  transactionToEdit?: TransactionResponse | null;
  todayDate?: string;
  categoriesApi?: CategoriesApi;
  transactionsApi?: Partial<TransactionsApi>;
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

function toEditFormValues(transaction: TransactionResponse): TransactionDraft {
  return {
    type: transaction.type,
    amount: formatDecimalAmountForInput(transaction.amount),
    categoryId: transaction.category.id,
    occurredAt: transaction.occurredAt,
    description: transaction.description ?? "",
  };
}

export function TransactionModal({
  open,
  initialType = "EXPENSE",
  transactionToEdit = null,
  todayDate: explicitTodayDate,
  categoriesApi,
  transactionsApi,
  generateIdempotencyKey,
  onClose,
  onSuccess,
}: TransactionModalProps) {
  const isEditing = transactionToEdit !== null;
  const todayDate = explicitTodayDate ?? getTodaySaoPauloDate();

  const {
    draft,
    isDirty: isCreateDirty,
    updateField: updateDraftField,
    setType: setDraftType,
    resetDraft,
  } = useTransactionDraft({
    initialType,
    todayDate,
  });

  const editBaseline = useMemo<TransactionDraft | null>(
    () => (transactionToEdit ? toEditFormValues(transactionToEdit) : null),
    [transactionToEdit],
  );

  const editDraft = useEditTransactionDraft({
    transactionId: open && transactionToEdit ? transactionToEdit.id : null,
    baseline: open && editBaseline ? editBaseline : null,
  });

  const activeValues = isEditing && editDraft.draft ? editDraft.draft : draft;
  const isDirty = isEditing ? editDraft.isDirty : isCreateDirty;

  const {
    status: categoriesStatus,
    items: categories,
    reload: reloadCategories,
  } = useCategories({
    type: activeValues.type,
    enabled: open,
    api: categoriesApi,
  });

  const createTransactionFn = transactionsApi?.createTransaction;
  const createApi = useMemo(
    () =>
      createTransactionFn
        ? { createTransaction: createTransactionFn }
        : defaultTransactionsApi,
    [createTransactionFn],
  );
  const updateTransactionFn = transactionsApi?.updateTransaction;
  const updateApi = useMemo(
    () =>
      updateTransactionFn
        ? { updateTransaction: updateTransactionFn }
        : defaultTransactionsApi,
    [updateTransactionFn],
  );

  const createMutation = useCreateTransaction({
    api: createApi,
    generateIdempotencyKey,
  });
  const updateMutation = useUpdateTransaction({
    api: updateApi,
  });

  const isSubmitting = isEditing
    ? updateMutation.isSubmitting
    : createMutation.isSubmitting;
  const submitError = isEditing
    ? updateMutation.submitError
    : createMutation.submitError;

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [isDiscardDialogOpen, setIsDiscardDialogOpen] = useState(false);

  const amountRef = useRef<HTMLInputElement>(null);
  const categoryRef = useRef<HTMLSelectElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const descriptionRef = useRef<HTMLInputElement>(null);

  function updateActiveField<K extends keyof TransactionDraft>(
    field: K,
    value: TransactionDraft[K],
  ): void {
    if (isEditing) {
      editDraft.updateField(field, value);
      return;
    }
    updateDraftField(field, value);
  }

  function updateActiveType(nextType: TransactionType): void {
    if (isEditing) {
      editDraft.setType(nextType);
      return;
    }
    setDraftType(nextType);
  }

  function resetActiveError(): void {
    if (isEditing) {
      updateMutation.resetError();
      return;
    }
    createMutation.resetError();
  }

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
    createMutation.resetIntent();
    updateMutation.resetError();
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
    if (!isEditing) {
      resetDraft();
      createMutation.resetIntent();
    } else {
      editDraft.clearDraft();
      updateMutation.resetError();
    }
    onClose();
  }

  function handleReviewData(): void {
    resetActiveError();
    amountRef.current?.focus();
  }

  async function executeSubmit(): Promise<void> {
    const schema = createTransactionFormSchema(todayDate);
    const parsed = schema.safeParse(activeValues);
    if (!parsed.success) {
      const nextErrors = extractTransactionFieldErrors(parsed.error);
      setFieldErrors(nextErrors);
      resetActiveError();
      focusFirstInvalidField(nextErrors);
      return;
    }

    setFieldErrors({});

    if (transactionToEdit) {
      const updated = await updateMutation.update(transactionToEdit.id, {
        type: parsed.data.type,
        amount: parsed.data.amount,
        categoryId: parsed.data.categoryId,
        occurredAt: parsed.data.occurredAt,
        description: parsed.data.description ?? null,
      });
      if (updated) {
        editDraft.clearDraft();
        setFieldErrors({});
        onSuccess(updated);
      }
      return;
    }

    const created = await createMutation.submit(parsed.data);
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

  const modalTitle = isEditing
    ? activeValues.type === "EXPENSE"
      ? "Editar despesa"
      : "Editar receita"
    : activeValues.type === "EXPENSE"
      ? "Nova despesa"
      : "Nova receita";
  const submitLabel = isEditing
    ? "Salvar alterações"
    : activeValues.type === "EXPENSE"
      ? "Salvar despesa"
      : "Salvar receita";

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
            value={activeValues.type}
            disabled={isSubmitting}
            onChange={(nextType) => {
              updateActiveType(nextType);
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
            value={activeValues.amount}
            onChange={(event) => {
              updateActiveField("amount", event.target.value);
            }}
            error={fieldErrors.amount}
            disabled={isSubmitting}
          />

          <CategorySelectField
            selectRef={categoryRef}
            value={activeValues.categoryId}
            items={categories}
            status={categoriesStatus}
            disabled={isSubmitting}
            error={fieldErrors.categoryId}
            onChange={(categoryId) => {
              updateActiveField("categoryId", categoryId);
            }}
            onRetry={reloadCategories}
          />

          <Input
            ref={dateRef}
            label="Data"
            name="occurredAt"
            type="date"
            max={todayDate}
            value={activeValues.occurredAt}
            onChange={(event) => {
              updateActiveField("occurredAt", event.target.value);
            }}
            error={fieldErrors.occurredAt}
            disabled={isSubmitting}
          />

          <Input
            ref={descriptionRef}
            label="Descrição (opcional)"
            name="description"
            type="text"
            value={activeValues.description}
            onChange={(event) => {
              updateActiveField("description", event.target.value);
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
