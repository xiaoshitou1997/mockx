import { Icon, addCollection } from "@iconify/react";
import { Box } from "@mui/material";
import type { SxProps, Theme } from "@mui/material/styles";
import evaCollection from "@iconify-json/eva/icons.json";
import solarCollection from "@iconify-json/solar/icons.json";

/**
 * 图标体系（对齐 minimals pro 的 eva/solar 图形语言，2026-12-13 H2）：
 * 离线注册整集（@iconify-json/eva + solar），构建期打包、运行时零请求。
 * 用法：<Iconify icon="eva:search-outline" size={20} />
 */
addCollection(evaCollection);
addCollection(solarCollection);

export function Iconify({ icon, size = 20, sx }: {
  icon: string;
  size?: number | string;
  sx?: SxProps<Theme>;
}) {
  // Box 包 Icon：获得 MUI sx 支持（同 material-kit-react MIT 版 Iconify 封装模式）
  return <Box component={Icon} icon={icon} sx={{ width: size, height: size, flex: "0 0 auto", ...sx }} />;
}
