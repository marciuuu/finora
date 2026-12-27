import { Button, Dialog } from "../../../shared/components";

export interface DiscardDraftDialogProps {
  open: boolean;
  onContinueEditing: () => void;
  onConfirmDiscard: () => void;
}

export function DiscardDraftDialog({
  open,
  onContinueEditing,
  onConfirmDiscard,
}: DiscardDraftDialogProps) {
  return (
    <Dialog
      open={open}
      role="alertdialog"
      title="Descartar o preenchimento?"
      description="Os dados preenchidos serão perdidos."
      closeOnBackdropClick={false}
      showCloseButton={false}
      onRequestClose={onContinueEditing}
    >
      <div className="flex flex-col gap-2 sm:flex-row-reverse">
        <Button variant="primary" fullWidth onClick={onContinueEditing}>
          Continuar preenchendo
        </Button>
        <Button variant="danger" fullWidth onClick={onConfirmDiscard}>
          Descartar
        </Button>
      </div>
    </Dialog>
  );
}
