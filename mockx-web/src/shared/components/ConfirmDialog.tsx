import { Button, Dialog, DialogActions, DialogContent, Divider, DialogTitle, Stack, Typography } from "@mui/material";
import { ReactNode } from "react";
import { useI18n } from "../../i18n";

/** minimal 对话框解剖：标题 + 正文 + 虚线分隔 + 浅灰操作区（取消 text / 确认 contained）。 */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  cancelLabel,
  destructive = false,
  pending = false,
  onConfirm,
  onClose,
  paperClassName,
}: {
  open: boolean;
  title: string;
  children: ReactNode;
  confirmLabel?: string;
  cancelLabel?: string;
  destructive?: boolean;
  pending?: boolean;
  onConfirm: () => void;
  onClose: () => void;
  /** e2e 锚点透传（如 .admin-delete-dialog）；不破坏统一族默认观感 */
  paperClassName?: string;
}) {
  const { t } = useI18n();
  return (
    <Dialog open={open} onClose={pending ? undefined : onClose} fullWidth maxWidth="xs" PaperProps={paperClassName ? { className: paperClassName } : undefined}>
      <DialogTitle>{title}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary">{children}</Typography>
      </DialogContent>
      <Divider sx={{ borderStyle: "dashed" }} />
      <DialogActions className="dialog-actions" sx={{ px: 2, py: 1.5 }}>
        <Stack direction="row" spacing={1} width="100%" justifyContent="flex-end">
          <Button color="inherit" disabled={pending} onClick={onClose}>{cancelLabel || t("Cancel")}</Button>
          <Button
            variant="contained"
            color={destructive ? "error" : "primary"}
            disabled={pending}
            onClick={onConfirm}
          >
            {confirmLabel || t("Confirm")}
          </Button>
        </Stack>
      </DialogActions>
    </Dialog>
  );
}
