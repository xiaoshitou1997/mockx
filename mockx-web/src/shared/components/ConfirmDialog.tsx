import { Button, Dialog, DialogActions, DialogContent, Divider, DialogTitle, Stack, TextField, Typography } from "@mui/material";
import { ReactNode, useEffect, useState } from "react";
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
  /** 输入确认模式（统一规范 §3.6，2026-12-22 D3 裁决）：传入需照抄的短语（如工作区名），确认按钮在输入一致前禁用——最强破坏力的确认形态 */
  confirmPhrase,
  confirmPhrasePlaceholder,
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
  confirmPhrase?: string;
  confirmPhrasePlaceholder?: string;
}) {
  const { t } = useI18n();
  const [phrase, setPhrase] = useState("");
  useEffect(() => { if (!open) setPhrase(""); }, [open]);
  const phraseOk = confirmPhrase === undefined || phrase === confirmPhrase;
  return (
    <Dialog open={open} onClose={pending ? undefined : onClose} fullWidth maxWidth="xs" PaperProps={paperClassName ? { className: paperClassName } : undefined}>
      <DialogTitle sx={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{title}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary" sx={{ wordBreak: "break-all" }}>{children}</Typography>
        {confirmPhrase !== undefined && (
          <TextField
            fullWidth
            size="small"
            sx={{ mt: 2 }}
            placeholder={confirmPhrasePlaceholder}
            value={phrase}
            disabled={pending}
            onChange={(e) => setPhrase(e.target.value)}
            slotProps={{ htmlInput: { "aria-label": confirmPhrasePlaceholder || title } }}
          />
        )}
      </DialogContent>
      <Divider sx={{ borderStyle: "dashed" }} />
      <DialogActions className="dialog-actions" sx={{ px: 2, py: 1.5 }}>
        <Stack direction="row" spacing={1} width="100%" justifyContent="flex-end">
          <Button color="inherit" disabled={pending} onClick={onClose}>{cancelLabel || t("Cancel")}</Button>
          <Button
            variant="contained"
            color={destructive ? "error" : "primary"}
            disabled={pending || !phraseOk}
            onClick={onConfirm}
          >
            {confirmLabel || t("Confirm")}
          </Button>
        </Stack>
      </DialogActions>
    </Dialog>
  );
}
