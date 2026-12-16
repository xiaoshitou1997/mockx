import { Button, Paper, Skeleton, Stack, Typography } from "@mui/material";
import { useRequestSequence } from "../../shared/hooks/useRequestSequence";
import { Iconify } from "../../components/iconify";
import { useEffect, useRef, useState } from "react";
import { managementApi, ManagementOverview } from "../../api";
import { useI18n } from "../../i18n";
import { notify, status } from "../../shared/components/Page";
import { useNotification } from "../../shared/components/Notification";
import { ManagementPanelsGrid } from "../templates/PanelsRenderer";

export function ManagementPanel({ serverId }: { serverId: number }) {
  const { t } = useI18n();
  const { notifyError } = useNotification();
  const [data, setData] = useState<ManagementOverview>();
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  // 5 秒轮询在服务不可达时会持续失败：只在失败状态翻转时提示一次，避免每轮弹同一条错误
  const failing = useRef(false);
  // 请求序号：5s 轮询 + 手动刷新并发时丢弃过期响应，避免旧轮询结果覆盖新数据
  const { begin, isCurrent } = useRequestSequence();

  const load = () => {
    const sequence = begin();
    setLoading(true);
    notify(
      managementApi.overview(serverId, 0).then((next) => {
        if (!isCurrent(sequence)) return;
        setData(next);
        setLoadFailed(false);
        failing.current = false;
      }).finally(() => { if (isCurrent(sequence)) setLoading(false); }),
      () => {},
      (message) => {
        if (!isCurrent(sequence) || failing.current) return;
        failing.current = true;
        notifyError(message);
      },
      () => { if (isCurrent(sequence)) setLoadFailed(true); },
    );
  };
  useEffect(() => { failing.current = false; load(); const t = setInterval(load, 5000); return () => clearInterval(t); }, [serverId]);

  if (loading && !data) return <Stack spacing={1} sx={{ py: 2 }}><Skeleton variant="rounded" height={28} width={180} /><Skeleton variant="rounded" height={56} /><Skeleton variant="rounded" height={96} /></Stack>;
  if (!data) {
    // 首次加载失败：给出明确提示与重试，避免管理页空白
    return loadFailed ? <Paper variant="outlined" className="state-panel">
      <Typography variant="h6">{t("Unable to load this page.")}</Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>{t("Try again in a moment.")}</Typography>
      <Button variant="outlined" onClick={load}>{t("Refresh")}</Button>
    </Paper> : null;
  }

  return (
    <Stack spacing={2}>
      <Stack direction="row" justifyContent="space-between" alignItems="center">
        <Stack direction="row" spacing={1} alignItems="center">
          <Typography variant="body2" color="text.secondary">
            {data.server.host}:{data.server.port}
          </Typography>
          {status(data.server.status, t)}
        </Stack>
        <Button size="small" startIcon={<Iconify icon="eva:refresh-outline" size={20} />} onClick={load}>{t("Refresh")}</Button>
      </Stack>

      {data.panels.length === 0 ? (
        <Typography color="text.secondary" className="management-empty">
          {t("This server has no business panels. Templates can declare panels to render business data here.")}
        </Typography>
      ) : (
        <ManagementPanelsGrid panels={data.panels} cache={data.cache} store={data.store || {}} sessions={data.sessions || []} />
      )}
    </Stack>
  );
}
