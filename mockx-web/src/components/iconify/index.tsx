import { Icon, addCollection } from "@iconify/react";
import { Box } from "@mui/material";
import type { SxProps, Theme } from "@mui/material/styles";
import usedIcons from "./used-icons.json";

/**
 * 图标体系（对齐 minimals pro 的 eva/solar 图形语言，2026-12-13 H2）：
 * 按需注册子集（used-icons.json 由 scripts/gen-used-icons.mjs 构建期扫描生成），运行时零请求且不打包全集。
 * 用法：<Iconify icon="eva:search-outline" size={20} />
 */
addCollection(usedIcons.eva);
addCollection(usedIcons.solar);

export function Iconify({ icon, size = 20, sx }: {
  icon: string;
  size?: number | string;
  sx?: SxProps<Theme>;
}) {
  // Box 包 Icon：获得 MUI sx 支持（同 material-kit-react MIT 版 Iconify 封装模式）
  return <Box component={Icon} icon={icon} sx={{ width: size, height: size, flex: "0 0 auto", ...sx }} />;
}
