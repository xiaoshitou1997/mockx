import { CssBaseline, SvgIcon, ThemeProvider, createTheme, Shadows, Theme } from "@mui/material";
import { zhCN } from "@mui/material/locale";
import { PaletteMode } from "@mui/material/styles";
import { ReactNode, createContext, useContext, useLayoutEffect, useMemo, useState } from "react";

/**
 * 主题核心移植自 minimal-ui-kit/material-kit-react (MIT) 的 src/theme/，
 * 适配 MUI 6（非 CSS 变量模式）+ MockX 的明暗双模式。
 */

const STORAGE_KEY = "mockx_color_mode";

export interface SettingsContextValue {
  mode: PaletteMode;
  toggleColorMode: () => void;
  setMode: (mode: PaletteMode) => void;
  preset: PresetColor;
  setPreset: (preset: PresetColor) => void;
  stretch: boolean;
  setStretch: (stretch: boolean) => void;
  resetSettings: () => void;
}

const SettingsContext = createContext<SettingsContextValue | undefined>(undefined);
const ColorModeContext = SettingsContext;

const initialMode = (): PaletteMode => {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (saved === "light" || saved === "dark") return saved;
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
};

// dashboard hero 渐变末端深色（pro app-overview 同款 2026-12-12 对齐；单一色彩源——色板定义地=门禁豁免文件）
export const HERO_GRADIENT_END = '#161C24';

const varAlpha = (color: string, a: number) => {
  const r = parseInt(color.slice(1, 3), 16);
  const g = parseInt(color.slice(3, 5), 16);
  const b = parseInt(color.slice(5, 7), 16);
  return `rgba(${r},${g},${b},${a})`;
};

/** minimals 业务阴影三档（同 minimal theme core/custom-shadows；数值为付费版预览 2026-12-10 实测） */
type CustomShadows = { card: string; dropdown: string; dialog: string };

declare module "@mui/material/styles" {
  interface Theme {
    customShadows: CustomShadows;
  }
  interface ThemeOptions {
    customShadows?: CustomShadows;
  }
  /** minimals 色阶在 MUI 的 light/main/dark 之外还有 lighter/darker 两档（同开源版 theme/core/extend-theme-types.d.ts） */
  interface PaletteColor {
    lighter?: string;
    darker?: string;
  }
  /** 中性面：弹层标题条、表头等「纸面上再压一层」的底色（同 minimal palette background.neutral） */
  interface TypeBackground {
    neutral: string;
  }
}

/** minimal theme-config.ts palette（minimals.cc 付费版 v7.7 实测值，明暗共用同一灰阶） */
const lightGrey = {
  50: "#FCFDFD",
  100: "#F9FAFB",
  200: "#F4F6F8",
  300: "#DFE3E8",
  400: "#C4CDD5",
  500: "#919EAB",
  600: "#637381",
  700: "#454F5B",
  800: "#1C252E",
  900: "#141A21",
};

/** minimal 主色（minimals.cc 付费版 v7.7 实测值；明暗两态共用同一主色，暗色对比由组件层用 light/darker 变体承载） */
export type PresetColor = "default" | "cyan" | "purple" | "blue" | "orange" | "red";

export const PRIMARY_PRESETS: Record<PresetColor, { lighter: string; light: string; main: string; dark: string; darker: string }> = {
  default: { lighter: "#C8FAD6", light: "#5BE49B", main: "#00A76F", dark: "#007867", darker: "#004B50" },
  cyan: { lighter: "#CCF4FE", light: "#68CDF9", main: "#078DEE", dark: "#0351AB", darker: "#012972" },
  purple: { lighter: "#EBD6FD", light: "#B985F4", main: "#7635dc", dark: "#431A9E", darker: "#200A65" },
  blue: { lighter: "#D1E9FF", light: "#76B0F1", main: "#2065D1", dark: "#103996", darker: "#061B64" },
  orange: { lighter: "#FEF4D6", light: "#FED680", main: "#FDA92D", dark: "#B66816", darker: "#793908" },
  red: { lighter: "#FFE3D5", light: "#FF9882", main: "#FF3030", dark: "#B71833", darker: "#7A0930" },
};

const primaryLight = PRIMARY_PRESETS.default;
const secondaryLight = { lighter: "#EFD6FF", light: "#C684FF", main: "#8E33FF", dark: "#5119B7", darker: "#27097A" };
const infoColor = { lighter: "#CAFDF5", light: "#61F3F3", main: "#00B8D9", dark: "#006C9C", darker: "#003768" };
const successColor = { lighter: "#D3FCD2", light: "#77ED8B", main: "#22C55E", dark: "#118D57", darker: "#065E49" };
const warningColor = { lighter: "#FFF5CC", light: "#FFD666", main: "#FFAB00", dark: "#B76E00", darker: "#7A4100" };
const errorColor = { lighter: "#FFE9D5", light: "#FFAC82", main: "#FF5630", dark: "#B71D18", darker: "#7A0916" };

/** minimal shadows.ts：25 档三段式阴影（0.2/0.14/0.12 透明度） */
function createShadows(channelHex: string, dark: boolean): Shadows {
  const r = parseInt(channelHex.slice(0, 2), 16);
  const g = parseInt(channelHex.slice(2, 4), 16);
  const b = parseInt(channelHex.slice(4, 6), 16);
  const c = (a: number) => `rgba(${r},${g},${b},${dark ? a + 0.08 : a})`;
  const c1 = c(0.2), c2 = c(0.14), c3 = c(0.12);
  const shadow = (i: number) => {
    const map: Record<number, string> = {
      1: `0px 2px 1px -1px ${c1},0px 1px 1px 0px ${c2},0px 1px 3px 0px ${c3}`,
      2: `0px 3px 1px -2px ${c1},0px 2px 2px 0px ${c2},0px 1px 5px 0px ${c3}`,
      3: `0px 3px 3px -2px ${c1},0px 3px 4px 0px ${c2},0px 1px 8px 0px ${c3}`,
      4: `0px 2px 4px -1px ${c1},0px 4px 5px 0px ${c2},0px 1px 10px 0px ${c3}`,
      5: `0px 3px 5px -1px ${c1},0px 5px 8px 0px ${c2},0px 1px 14px 0px ${c3}`,
      6: `0px 3px 5px -1px ${c1},0px 6px 10px 0px ${c2},0px 1px 18px 0px ${c3}`,
      7: `0px 4px 5px -2px ${c1},0px 7px 10px 1px ${c2},0px 2px 16px 1px ${c3}`,
      8: `0px 5px 5px -3px ${c1},0px 8px 10px 1px ${c2},0px 3px 14px 2px ${c3}`,
    };
    return map[i];
  };
  // 高档位用 z8 变体（minimal 实际只用低档），这里生成 1-8 档 + 复用
  const list = ["none"];
  for (let i = 1; i <= 24; i++) list.push(shadow(Math.min(i, 8)));
  return list as unknown as Shadows;
}

/** minimal typography.ts：双字体 + h1-h3 用 Barlow（minimals 付费版实测 800/800/700） */
// 正文字体栈取付费版预览的运行态实测值（图表 fontFamily 即主题 typography.fontFamily，2026-12-10）：
// 首选 Public Sans Variable，其后是系统栈与 emoji 字体
const FONT_PRIMARY = '"Public Sans Variable", -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif, "Apple Color Emoji", "Segoe UI Emoji", "Segoe UI Symbol"';
const FONT_SECONDARY = '"Public Sans Variable", "Public Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
const FONT_DISPLAY = '"Barlow", -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif';

const pxToRem = (px: number, base = 16) => `${px / base}rem`;

const createCustomShadows = (dark: boolean): CustomShadows => {
  // 暗色用黑基、浅色用 grey-500 基
  const c = (a: number) => varAlpha(dark ? "#000000" : lightGrey[500], a);
  return {
    card: `0 0 2px 0 ${c(0.2)}, 0 12px 24px -4px ${c(0.12)}`,
    dropdown: `0 0 2px 0 ${c(0.24)}, -20px 20px 40px -4px ${c(0.24)}`,
    dialog: `-40px 40px 80px -8px ${varAlpha("#000000", 0.24)}`,
  };
};

const makeTheme = (mode: PaletteMode, preset: PresetColor = "default") => {
  const dark = mode === "dark";
  const g = lightGrey;
  const p = PRIMARY_PRESETS[preset] || PRIMARY_PRESETS.default;
  const s = secondaryLight;
  const customShadows = createCustomShadows(dark);

  return createTheme({
    customShadows,
    palette: {
      mode,
      primary: { ...p, contrastText: "#FFFFFF" },
      secondary: { ...s, contrastText: "#FFFFFF" },
      info: { ...infoColor, contrastText: "#FFFFFF" },
      success: { ...successColor, contrastText: "#ffffff" },
      warning: { ...warningColor, contrastText: "#1C252E" },
      error: { ...errorColor, contrastText: "#FFFFFF" },
      background: { default: dark ? lightGrey[900] : "#FFFFFF", paper: dark ? lightGrey[800] : "#FFFFFF", neutral: dark ? "#28323D" : lightGrey[200] },
      text: {
        primary: dark ? "#FFFFFF" : lightGrey[800],
        secondary: dark ? lightGrey[500] : lightGrey[600],
        disabled: dark ? lightGrey[600] : lightGrey[500],
      },
      // minimal 灰阶 10 级接线（此前 palette.grey 未扩展，组件层 grey[500..900] 全部落到 MUI 默认 #9E9E9E/#424242，
        // 与 minimal #919EAB/#1C252E 不同色——2026-12-12 徽标实拍暴露后系统级补齐）
      grey: g,
      divider: varAlpha(g[500], 0.2),
      action: {
        hover: varAlpha(g[500], 0.08),
        selected: varAlpha(g[500], 0.16),
        focus: varAlpha(g[500], 0.24),
        disabled: varAlpha(g[500], 0.8),
        disabledBackground: varAlpha(g[500], 0.24),
        disabledOpacity: 0.48,
      },
    },
    shape: { borderRadius: 8 },
    shadows: createShadows(dark ? "000000" : lightGrey[500].replace("#", ""), dark),
    typography: {
      fontFamily: FONT_PRIMARY,
      fontWeightLight: "300",
      fontWeightRegular: "400",
      fontWeightMedium: "500",
      fontWeightBold: "700",
      // h1–h3 响应式阶梯同 minimal typography responsiveFontSizes（开源版源码 MIT；基准值与付费版预览实测一致，
      // restoration-spec §1.3）：h1 40→52/58/64、h2 32→40/44/48、h3 24→26/30/32
      h1: { fontFamily: FONT_DISPLAY, fontWeight: 800, lineHeight: 1.25, fontSize: pxToRem(40),
        "@media (min-width: 600px)": { fontSize: pxToRem(52) },
        "@media (min-width: 900px)": { fontSize: pxToRem(58) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(64) } },
      h2: { fontFamily: FONT_DISPLAY, fontWeight: 800, lineHeight: 1.3333, fontSize: pxToRem(32),
        "@media (min-width: 600px)": { fontSize: pxToRem(40) },
        "@media (min-width: 900px)": { fontSize: pxToRem(44) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(48) } },
      h3: { fontFamily: FONT_DISPLAY, fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(24),
        "@media (min-width: 600px)": { fontSize: pxToRem(26) },
        "@media (min-width: 900px)": { fontSize: pxToRem(30) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(32) } },
      h4: { fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(20),
        "@media (min-width: 900px)": { fontSize: pxToRem(24) } },
      // h4–h6 响应式档（同 minimal typography responsiveFontSizes；付费版预览多视口实测 2026-12-10：
      // h4 ≥900=24、h5 ≥600=19/以下 18、h6 ≥600=18/以下 17）
      h5: { fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(18) }, // MIT 一致，无桌面 bump
      h6: { fontWeight: 600, lineHeight: 28 / 18, fontSize: pxToRem(17), "@media (min-width: 600px)": { fontSize: pxToRem(18) } },
      subtitle1: { fontWeight: 600, lineHeight: 1.5, fontSize: "1rem" },
      subtitle2: { fontWeight: 600, lineHeight: 22 / 14, fontSize: "0.875rem" },
      body1: { lineHeight: 1.5, fontSize: "1rem" },
      body2: { lineHeight: 22 / 14, fontSize: "0.875rem" },
      caption: { lineHeight: 1.5, fontSize: "0.75rem" },
      overline: { fontWeight: 700, lineHeight: 1.5, fontSize: "0.75rem", textTransform: "uppercase" },
      button: { fontWeight: 700, lineHeight: 24 / 14, fontSize: "0.875rem", textTransform: "unset" },
    },
    components: {
    // 骨架改 wave 波纹并放缓：pulse 的透明度脉冲是页面切换「一闪一闪」的元凶（2026-12-22）
    MuiSkeleton: { defaultProps: { animation: "wave" }, styleOverrides: { root: { animationDuration: "1600ms" } } },
      /** minimal components.tsx 覆写集合（minimals 付费版实测：字段全线 56px 中档，密集编辑器行内仍显式 size="small"） */
      MuiButton: {
        defaultProps: { disableElevation: true },
        styleOverrides: {
          // 上游 components.tsx：transition ['all'] shorter；pro 实测按钮静态无阴影（此前柔影有误，2026-12-12 全站测绘）
          root: { minHeight: 36, borderRadius: 8, transition: "all 200ms ease" },
          contained: { padding: "6px 12px" },
          // 文字按钮 hover = action.hover 同源（2026-12-14 pro 实测 grey-500@8%；MUI 默认 text.primary@4% 偏弱）
          text: { "&:hover": { backgroundColor: varAlpha(dark ? "#FFFFFF" : g[500], 0.08) } },
          containedInherit: {
            color: dark ? lightGrey[900] : "#FFFFFF",
            backgroundColor: dark ? "#FFFFFF" : lightGrey[800],
            boxShadow: "none",
            "&:hover": {
              color: dark ? lightGrey[900] : "#FFFFFF",
              backgroundColor: dark ? lightGrey[300] : lightGrey[700],
              boxShadow: "none",
            },
          },
          sizeLarge: { minHeight: 48 },
          sizeSmall: { minHeight: 34, padding: "4px 10px" },
        },
      },
      MuiPaper: {
        defaultProps: { elevation: 0 },
        styleOverrides: {
          root: { backgroundImage: "none" },
          outlined: { borderColor: varAlpha(g[500], 0.16) },
        },
      },
      MuiCard: {
        styleOverrides: {
          root: {
            zIndex: 0,
            position: "relative",
            boxShadow: customShadows.card,
            borderRadius: 16,
          },
        },
      },
      MuiCardHeader: {
        defaultProps: { titleTypographyProps: { variant: "h6" }, subheaderTypographyProps: { variant: "body2" } },
        styleOverrides: { root: { padding: "24px 24px 0" } },
      },
      MuiDialog: {
        styleOverrides: {
          paper: {
            borderRadius: 16,
            boxShadow: customShadows.dialog,
          },
        },
      },
      MuiPopover: {
        styleOverrides: {
          paper: {
            borderRadius: 10,
            backgroundImage: "none",
            backgroundColor: varAlpha(dark ? lightGrey[800] : "#FFFFFF", 0.9),
            backdropFilter: "blur(6px)",
            boxShadow: customShadows.dropdown,
          },
        },
      },
      MuiButtonBase: {
        styleOverrides: {
          // pro 保留浏览器默认键盘焦点环；mockx focusVisible outline 宽 0 不可见——可达性修复
          root: { "&.Mui-focusVisible": { outline: `2px solid ${dark ? "#FFFFFF" : g[800]}`, outlineOffset: 2 } },
        },
      },
      MuiMenu: {
        styleOverrides: {
          // pro 菜单几何（form-state-matrix）：paper 内边距 4px，list 自身归零
          paper: { padding: 4 },
        },
      },
      MuiCheckbox: {
        defaultProps: {
          size: "small",
          icon: (
            <SvgIcon>
              <path d="M17.9 2.318A5 5 0 0 1 22.895 7.1l.005.217v10a5 5 0 0 1-4.783 4.995l-.217.005h-10a5 5 0 0 1-4.995-4.783l-.005-.217v-10a5 5 0 0 1 4.783-4.996l.217-.004h10Zm-.5 1.5h-9a4 4 0 0 0-4 4v9a4 4 0 0 0 4 4h9a4 4 0 0 0 4-4v-9a4 4 0 0 0-4-4Z" />
            </SvgIcon>
          ),
          checkedIcon: (
            <SvgIcon>
              <path d="M17 2a5 5 0 0 1 5 5v10a5 5 0 0 1-5 5H7a5 5 0 0 1-5-5V7a5 5 0 0 1 5-5Zm-1.625 7.255-4.13 4.13-1.75-1.75a.881.881 0 0 0-1.24 0c-.34.34-.34.89 0 1.24l2.38 2.37c.17.17.39.25.61.25.23 0 .45-.08.62-.25l4.75-4.75c.34-.34.34-.89 0-1.24a.881.881 0 0 0-1.24 0Z" />
            </SvgIcon>
          ),
          indeterminateIcon: (
            <SvgIcon>
              <path d="M17,2 C19.7614,2 22,4.23858 22,7 L22,7 L22,17 C22,19.7614 19.7614,22 17,22 L17,22 L7,22 C4.23858,22 2,19.7614 2,17 L2,17 L2,7 C2,4.23858 4.23858,2 7,2 L7,2 Z M15,11 L9,11 C8.44772,11 8,11.4477 8,12 C8,12.5523 8.44772,13 9,13 L15,13 C15.5523,13 16,12.5523 16,12 C16,11.4477 15.5523,11 15,11 Z" />
            </SvgIcon>
          ),
        },
      },
      MuiRadio: {
        defaultProps: {
          size: "small",
          icon: (
            <SvgIcon>
              <path
                d="M12 2C13.9778 2 15.9112 2.58649 17.5557 3.6853C19.2002 4.78412 20.4819 6.3459 21.2388 8.17317C21.9957 10.0004 22.1937 12.0111 21.8079 13.9509C21.422 15.8907 20.4696 17.6725 19.0711 19.0711C17.6725 20.4696 15.8907 21.422 13.9509 21.8079C12.0111 22.1937 10.0004 21.9957 8.17317 21.2388C6.3459 20.4819 4.78412 19.2002 3.6853 17.5557C2.58649 15.9112 2 13.9778 2 12C2 6.477 6.477 2 12 2ZM12 3.5C9.74566 3.5 7.58365 4.39553 5.98959 5.98959C4.39553 7.58365 3.5 9.74566 3.5 12C3.5 14.2543 4.39553 16.4163 5.98959 18.0104C7.58365 19.6045 9.74566 20.5 12 20.5C14.2543 20.5 16.4163 19.6045 18.0104 18.0104C19.6045 16.4163 20.5 14.2543 20.5 12C20.5 9.74566 19.6045 7.58365 18.0104 5.98959C16.4163 4.39553 14.2543 3.5 12 3.5Z"
                fill="currentColor"
              />
            </SvgIcon>
          ),
          checkedIcon: (
            <SvgIcon>
              <path
                fillRule="evenodd"
                clipRule="evenodd"
                d="M12 2C6.477 2 2 6.477 2 12C2 17.523 6.477 22 12 22C17.523 22 22 17.523 22 12C22 6.477 17.523 2 12 2ZM12 8C10.9391 8 9.92172 8.42143 9.17157 9.17157C8.42143 9.92172 8 10.9391 8 12C8 13.0609 8.42143 14.0783 9.17157 14.8284C9.92172 15.5786 10.9391 16 12 16C13.0609 16 14.0783 15.5786 14.8284 14.8284C15.5786 14.0783 16 13.0609 16 12C16 10.9391 15.5786 9.92172 14.8284 9.17157C14.0783 8.42143 13.0609 8 12 8Z"
                fill="currentColor"
              />
            </SvgIcon>
          ),
        },
      },
      MuiInputLabel: {
        styleOverrides: {
          root: {
            // 状态矩阵走查（pro /dashboard/user/new 实测）：resting 15px 灰 500；
            // 聚焦/有值转深文本色 + 600（pro 覆写了 MUI 默认的主绿聚焦反馈）
            color: g[500],
            "&:not(.MuiInputLabel-shrink)": { fontSize: 15 },
            // 禁用态不吃聚焦/有值的深色规则（pro/MUI 禁用 label = text.disabled 灰）
            // 2026-12-12 pro text-field 实拍修正：聚焦/有值 = 16px/600/灰 600（非墨色；早期测的是输入文字色）
            "&.Mui-focused:not(.Mui-disabled), &.MuiFormLabel-filled:not(.Mui-disabled)": { color: dark ? "#FFFFFF" : g[600], fontWeight: 600 },
          },
        },
      },
      MuiOutlinedInput: {
        styleOverrides: {
          // 凹槽缺口宽 = legend(0.75×fieldset 字号)，浮起 label = 0.75×16px——两者必须同基准，
          // 否则缺口恒窄 6%：EN 长标签被边框穿字（2026-12-21 EN+DPR1.25 探针实锤，全站级）
          notchedOutline: { borderColor: varAlpha(g[500], 0.2), fontSize: 16 },
          root: {
            borderRadius: 8,
            // pro 无聚焦光环，聚焦反馈 = 边框转深文本色（MUI 默认 2px）
            "&.Mui-focused .MuiOutlinedInput-notchedOutline": { borderColor: dark ? "#FFFFFF" : g[800] },
          },
        },
      },
      MuiInputBase: {
        styleOverrides: {
          root: {
            // pro 全局输入字号实测 15px（文本框输入/Select 触发器一致）
            fontSize: 15,
            // 主档 56 仅限默认尺寸单行字段；size="small" 回归 MUI 原生 40 档
            // （此前无差别 minHeight 把密集编辑器/表格分页的小字段也撑成 56——与 MUI 原生差距过大的根因）
            // 表格分页的行数选择器是行内密集控件，不入主档
            "&:not(.MuiInputBase-sizeSmall):not(.MuiInputBase-multiline):not(.MuiTablePagination-root *)": { minHeight: 56 },
            // 分页行数选择器钉 40 密集档（其内层 .MuiSelect-select 有 MUI 全局 1.4375em 同特异性后注入规则，压不住，故钉根元素）
            "&.MuiTablePagination-select": { minHeight: 40 },
          },
        },
      },
      MuiMenuItem: {
        styleOverrides: {
          root: {
            fontSize: "0.875rem",
            lineHeight: "22px",
            borderRadius: 6,
            // MUI 6 基线把 min-height 归 0、选中项默认主绿 20%——双类选择器压过基线
            //（pro 实测：常规菜单 40 档、选中 = 灰 500@16%、分页行数菜单 dense 34 档）
            "&.MuiMenuItem-root.MuiMenuItem-root": { minHeight: 40, padding: "6px 8px" },
            "&.Mui-selected.Mui-selected": { backgroundColor: varAlpha(g[500], 0.16) },
            "&.MuiTablePagination-menuItem.MuiTablePagination-menuItem": { minHeight: 34 },
          },
        },
      },
      MuiLink: { defaultProps: { underline: "hover" } },
      MuiTableCell: {
        styleOverrides: {
          head: {
            fontSize: "0.875rem",
            color: dark ? lightGrey[500] : lightGrey[600],
            fontWeight: 600,
            backgroundColor: dark ? "#28323D" : lightGrey[200],
            height: 57,
            padding: "0px 16px",
          },
          // pro 表格体行实测 77px（旧值 69 写死在此；内容约 37px：行内按钮/chip/双行时间），py 20 顶齐
          body: { height: 77, fontSize: "0.875rem", padding: "20px 16px" },
          sizeSmall: { height: 57, fontSize: "0.875rem", padding: "10px 16px" },
          root: { borderBottomColor: varAlpha(g[500], 0.2), padding: "16px" },
        },
      },
      MuiTableRow: {
        styleOverrides: {
          root: {
            transition: "background-color 120ms ease",
            // pro 行悬停实测灰 500@8%（无 hover prop 也生效——全站数据表交互语义统一）
            "&:hover": { backgroundColor: varAlpha(g[500], 0.08) },
          },
        },
      },
      // pro 表头排序激活态 = 墨色文字（MUI 默认 active 主绿，与 pro 不符；2026-12-12 表头排序接入时补）
      MuiTableSortLabel: {
        styleOverrides: {
          root: {
            color: "text.secondary",
            "&:hover": { color: "text.primary" },
            "&.Mui-active": { color: "text.primary", fontWeight: 600 },
            "& .MuiTableSortLabel-icon": { color: "inherit !important" },
          },
        },
      },
      MuiTabs: {
        styleOverrides: {
          // pro 实测：指示条为墨色（暗色白），非 MUI 默认主绿
          indicator: { backgroundColor: dark ? "#FFFFFF" : lightGrey[800] },
        },
      },
      MuiTab: {
        styleOverrides: {
          root: { minHeight: 42, fontWeight: 500, "&.Mui-selected": { fontWeight: 600 } },
        },
      },
      MuiListSubheader: {
        styleOverrides: {
          root: { fontSize: 11, fontWeight: 700, lineHeight: "16.5px", color: "text.secondary", backgroundColor: "transparent" },
        },
      },
      /** 视图切换/Agent 模式开关按钮落 36 档（此前 MUI 默认 40×40 超按钮档） */
      MuiToggleButton: {
        styleOverrides: {
          root: { height: 36, minWidth: 36, padding: "4px 8px", borderRadius: 8 },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: { borderRadius: 10, fontWeight: 600 },
          sizeSmall: { height: 24, fontSize: "0.75rem", borderRadius: 8 },
          /** minimal soft 风格（付费版实测：底=main @16% 双态一致，暗色文字用 light 变体） */
          colorPrimary: {
            backgroundColor: varAlpha(p.main, 0.16),
            color: dark ? p.lighter : p.dark,
          },
          colorSuccess: {
            backgroundColor: varAlpha(successColor.main, 0.16),
            color: dark ? successColor.lighter : successColor.dark,
          },
          colorWarning: {
            backgroundColor: varAlpha(warningColor.main, 0.16),
            color: dark ? warningColor.lighter : warningColor.dark,
          },
          colorError: {
            backgroundColor: varAlpha(errorColor.main, 0.16),
            color: dark ? errorColor.lighter : errorColor.dark,
          },
          colorInfo: {
            backgroundColor: varAlpha(infoColor.main, 0.16),
            color: dark ? infoColor.lighter : infoColor.dark,
          },
        },
      },
      MuiAppBar: { styleOverrides: { root: { boxShadow: "none" } } },
      MuiDrawer: { styleOverrides: { paper: { border: "none" } } },
      MuiList: { styleOverrides: { root: { padding: "8px", "&.MuiMenu-list": { padding: 0 } } } },
      MuiListItemButton: {
        styleOverrides: {
          root: {
            borderRadius: 8,
            marginBottom: 2,
            minHeight: 44,
            transition: "background-color 120ms ease, color 120ms ease",
          },
        },
      },
      MuiListItemIcon: { styleOverrides: { root: { minWidth: 36, color: "inherit" } } },
      MuiSelect: {
        styleOverrides: {
          outlined: { "& .MuiOutlinedInput-notchedOutline": { borderColor: varAlpha(g[500], 0.2) } },
        },
      },
      MuiAlert: {
        styleOverrides: {
          standardInfo: { backgroundColor: varAlpha(p.lighter, 0.6), color: dark ? "#FFFFFF" : lightGrey[800] },
          outlined: { borderColor: varAlpha(g[500], 0.2) },
        },
      },
      MuiFormControlLabel: { styleOverrides: { label: { fontSize: "0.875rem", lineHeight: "22px" } } },
      /** 分页圆码（minimals 实测：选中 32px 全圆 ink 底、白字，未选中 hover 灰） */
      MuiPaginationItem: {
        styleOverrides: {
          root: {
            borderRadius: "50%",
            minWidth: 32,
            height: 32,
            margin: "0 2px",
            fontWeight: 500,
            fontSize: "0.8125rem",
            "&:hover": { backgroundColor: varAlpha(g[500], 0.08) },
          },
          sizeSmall: { minWidth: 28, height: 28 },
          selected: {
            backgroundColor: dark ? "#FFFFFF" : lightGrey[800],
            color: dark ? lightGrey[900] : "#FFFFFF",
            "&:hover": { backgroundColor: dark ? "#FFFFFF" : lightGrey[800] },
          },
        },
      },
      MuiTablePagination: {
        styleOverrides: {
          toolbar: { minHeight: 52, paddingLeft: 8, paddingRight: 4 },
          selectLabel: { fontSize: "0.8125rem", color: "text.secondary" },
          displayedRows: { fontSize: "0.8125rem", color: "text.secondary" },
          select: { fontSize: "0.8125rem", "&:focus": { backgroundColor: "transparent" } },
        },
      },

      MuiTooltip: {
        styleOverrides: {
          tooltip: {
            backgroundColor: dark ? lightGrey[700] : lightGrey[800],
            color: "#FFFFFF",
            borderRadius: 6,
            fontSize: "0.75rem",
            padding: "4px 8px",
            boxShadow: customShadows.dropdown,
          },
          arrow: {
            color: dark ? lightGrey[700] : lightGrey[800],
          },
        },
      },

      MuiDialogTitle: {
        styleOverrides: {
          root: {
            fontSize: "1.125rem",
            fontWeight: 700,
            padding: "24px 24px 16px",
          },
        },
      },
      MuiDialogContent: {
        styleOverrides: {
          root: {
            padding: "0 24px 24px",
          },
        },
      },
      MuiDialogActions: {
        styleOverrides: {
          root: {
            padding: "16px 24px 24px",
            gap: 12,
          },
        },
      },
      MuiBackdrop: {
        styleOverrides: {
          // 上游 components.tsx：grey-900 @ 0.8、无 blur（2026-12-12 对齐源码定案）
          root: { backgroundColor: varAlpha("#141A21", 0.8) },
          invisible: { background: "transparent" },
        },
      },
    },
  }, zhCN);
};

const PRESET_KEY = "mockx_color_preset";
const STRETCH_KEY = "mockx_stretch_layout";

const initialPreset = (): PresetColor => {
  const saved = localStorage.getItem(PRESET_KEY);
  if (saved && saved in PRIMARY_PRESETS) return saved as PresetColor;
  return "default";
};

const initialStretch = (): boolean => localStorage.getItem(STRETCH_KEY) !== "0";

export function ColorModeProvider({ children }: { children: ReactNode }) {
  const [mode, setMode] = useState<PaletteMode>(initialMode);
  const [preset, setPresetState] = useState<PresetColor>(initialPreset);
  const [stretch, setStretchState] = useState<boolean>(initialStretch);

  const theme = useMemo(() => makeTheme(mode, preset), [mode, preset]);
  const toggleColorMode = () => setMode((current) => (current === "light" ? "dark" : "light"));
  const setPreset = (p: PresetColor) => {
    localStorage.setItem(PRESET_KEY, p);
    setPresetState(p);
  };
  const setStretch = (s: boolean) => {
    localStorage.setItem(STRETCH_KEY, s ? "1" : "0");
    setStretchState(s);
  };
  const resetSettings = () => {
    setMode("light");
    setPreset("default");
    setStretch(false);
  };

  useLayoutEffect(() => {
    localStorage.setItem(STORAGE_KEY, mode);
    document.documentElement.dataset.colorScheme = mode;
    document.documentElement.style.colorScheme = mode;
  }, [mode]);

  const value: SettingsContextValue = {
    mode,
    toggleColorMode,
    setMode,
    preset,
    setPreset,
    stretch,
    setStretch,
    resetSettings,
  };

  return (
    <SettingsContext.Provider value={value}>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        {children}
      </ThemeProvider>
    </SettingsContext.Provider>
  );
}

export function useSettings() {
  const value = useContext(SettingsContext);
  if (!value) throw new Error("SettingsProvider is required");
  return value;
}

export function useColorMode() {
  return useSettings();
}

export { varAlpha, FONT_PRIMARY, FONT_SECONDARY, FONT_DISPLAY };
export type { Theme };
