import { Alert, Button, Snackbar } from "@mui/material";
import { createContext, ReactNode, useCallback, useContext, useMemo, useState } from "react";
import { useI18n } from "../../i18n";

type NotificationAction = { label: string; onClick: () => void };

type NotificationValue = {
  notifyError: (message: string, action?: NotificationAction) => void;
  notifySuccess: (message: string, action?: NotificationAction) => void;
  notifyWarning: (message: string, action?: NotificationAction) => void;
  /** 危险/治理动作（删除、吊销、禁用）的完成确认：中性 ink 底——success 绿仅正向成就（保存/创建/复制） */
  notifyDone: (message: string, action?: NotificationAction) => void;
};

const NotificationContext = createContext<NotificationValue | undefined>(undefined);

export function NotificationProvider({ children }: { children: ReactNode }) {
  const { t } = useI18n();
  const [notification, setNotification] = useState<{ message: string; severity?: "error" | "success" | "warning"; action?: NotificationAction }>();
  const close = () => setNotification(undefined);
  // 稳定的回调与 context 值：弹提示不应触发全部消费方重渲染，
  // 也不应让依赖 notifyError 的 useEffect 重新执行（例如打开中的编辑弹窗被重置）。
  const notifyError = useCallback((message: string, action?: NotificationAction) => setNotification({ message, severity: "error", action }), []);
  const notifySuccess = useCallback((message: string, action?: NotificationAction) => setNotification({ message, severity: "success", action }), []);
  const notifyWarning = useCallback((message: string, action?: NotificationAction) => setNotification({ message, severity: "warning", action }), []);
  const notifyDone = useCallback((message: string, action?: NotificationAction) => setNotification({ message, severity: undefined, action }), []);
  const value = useMemo(() => ({ notifyError, notifySuccess, notifyWarning, notifyDone }), [notifyError, notifySuccess, notifyWarning, notifyDone]);

  return (
    <NotificationContext.Provider value={value}>
      {children}
      {/* HLD §6.6：全局通知锚定右上角，避免遮挡顶部居中的关键操作区 */}
      <Snackbar open={Boolean(notification)} autoHideDuration={notification?.action ? 10000 : 5000} onClose={close} anchorOrigin={{ vertical: "top", horizontal: "right" }}>
        <Alert severity={notification?.severity || "error"} variant="filled" onClose={close} closeText={t("Close")}
          action={notification?.action ? <Button color="inherit" size="small" onClick={() => { const onClick = notification.action!.onClick; close(); onClick(); }}>{notification.action.label}</Button> : undefined}>
          {notification?.message}
        </Alert>
      </Snackbar>
    </NotificationContext.Provider>
  );
}

export function useNotification() {
  const value = useContext(NotificationContext);
  if (!value) throw new Error("NotificationProvider is required");
  return value;
}
