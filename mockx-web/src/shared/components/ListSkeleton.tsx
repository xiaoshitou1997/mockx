import { useEffect, useState } from "react";
import { Skeleton, Stack } from "@mui/material";

// 骨架延迟门（HLD §6.12 族 2 立法：加载 <300ms 不得闪骨架帧）：
// 挂载 250ms 后才渲染骨架——快数据（缓存/小表）骨架从未出现，消除进入/切换页面的闪烁
function useDeferredVisible(delayMs = 250): boolean {
  const [visible, setVisible] = useState(false);
  useEffect(() => {
    const timer = setTimeout(() => setVisible(true), delayMs);
    return () => clearTimeout(timer);
  }, [delayMs]);
  return visible;
}

/** 列表行骨架：圆点 + 协议标签 + 两行文本 + 状态徽标，匹配日志/表格行的节奏。 */
export function ListSkeleton({ rows = 8 }: { rows?: number }) {
  const visible = useDeferredVisible();
  if (!visible) return null;
  return (
    <Stack spacing={2} className="list-skeleton" sx={{ py: 2.5, px: 2 }}>
      {Array.from({ length: rows }).map((_, index) => (
        <Stack key={index} direction="row" spacing={2} alignItems="center">
          <Skeleton variant="circular" width={10} height={10} />
          <Skeleton variant="rounded" width={56} height={22} sx={{ borderRadius: 1 }} />
          <Stack spacing={0.75} flex={1}>
            <Skeleton variant="text" width="30%" height={18} />
            <Skeleton variant="text" width="52%" height={14} />
          </Stack>
          <Skeleton variant="rounded" width={72} height={22} sx={{ borderRadius: 1 }} />
        </Stack>
      ))}
    </Stack>
  );
}

/** 卡片网格骨架：与 .server-grid 的卡片结构对应（标题行 + 地址块 + 描述 + 操作行）。 */
export function CardGridSkeleton({ cards = 6 }: { cards?: number }) {
  const visible = useDeferredVisible();
  if (!visible) return null;
  return (
    <Stack direction="row" flexWrap="wrap" gap={2.5} className="card-grid-skeleton" sx={{ py: 1 }}>
      {Array.from({ length: cards }).map((_, index) => (
        <Skeleton key={index} variant="rounded" width={340} height={168} sx={{ borderRadius: 2 }} />
      ))}
    </Stack>
  );
}
