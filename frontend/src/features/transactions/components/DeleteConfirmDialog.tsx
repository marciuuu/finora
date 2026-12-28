import { Alert, Button, Dialog } from "../../../shared/components";
import {
  formatExpenseBrl,
  formatIncomeBrl,
} from "../../../shared/formatters/currency";
import type { TransactionResponse } from "../model/transactionSchemas";

export interface DeleteConfirmDialogProps {
  open: boolean;
  transaction: TransactionResponse | null;
  isDeleting: boolean;
  errorMessage?: string | null;
  onCancel: () => void;
  onConfirm: () => void;
}

function buildTransactionSummary(transaction: TransactionResponse): string {
  const title = transaction.description?.trim() || transaction.category.name;
  const formattedAmount =
    transaction.type === "INCOME"
      ? formatIncomeBrl(transaction.amount)
      : formatExpenseBrl(transaction.amount);
  return `${title} (${formattedAmount})`;
}

export function DeleteConfirmDialog({
  open,
  transaction,
  isDeleting,
  errorMessage,
  onCancel,
  onConfirm,
}: DeleteConfirmDialogProps) {
  const description = transaction
    ? `Deseja excluir ${buildTransactionSummary(transaction)}? Essa ação remove o lançamento do histórico e do painel financeiro.`
    : "Essa ação remove o lançamento do histórico e do painel financeiro.";

  return (
    <Dialog
      open={open}
      role="alertdialog"
      title="Excluir lançamento?"
      description={description}
      closeOnBackdropClick={false}
      showCloseButton={false}
      onRequestClose={() => {
        if (!isDeleting) {
          onCancel();
        }
      }}
    >
      <div className="space-y-4">
        {errorMessage && <Alert variant="error">{errorMessage}</Alert>}

        <div className="flex flex-col gap-2 sm:flex-row sm:justify-end">
          <Button
            variant="secondary"
            fullWidth
            disabled={isDeleting}
            onClick={onCancel}
          >
            Cancelar
          </Button>
          <Button
            variant="danger"
            fullWidth
            isLoading={isDeleting}
            loadingText="Excluindo..."
            onClick={onConfirm}
          >
            Excluir
          </Button>
        </div>
      </div>
    </Dialog>
  );
}
