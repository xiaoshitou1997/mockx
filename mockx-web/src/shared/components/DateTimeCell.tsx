import { Tooltip, Typography } from "@mui/material";
import { useI18n } from "../../i18n";
import { shortDateTime } from "./Page";

/**
 * 时间单元格唯一出口（统一规范 §3.10，2026-12-22）：shortDateTime 短格式 + 悬浮完整时刻 + noWrap。
 * 替代各页手搓的 span title 原生提示与裸 shortDateTime；请求日志秒级两行制为既定特例不走此件。
 */
export function DateTimeCell({ value }: { value: string | undefined }) {
  const { locale } = useI18n();
  const full = value ? new Date(value).toLocaleString(locale) : "";
  return (
    <Tooltip title={full} disableHoverListener={!full} placement="top">
      <Typography component="span" variant="body2" noWrap sx={{ display: "block" }}>
        {shortDateTime(value, locale)}
      </Typography>
    </Tooltip>
  );
}
