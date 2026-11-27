import { CssBaseline, SvgIcon, ThemeProvider, createTheme, Shadows, Theme } from "@mui/material";
import { zhCN } from "@mui/material/locale";
import { PaletteMode, alpha } from "@mui/material/styles";
import { ReactNode, createContext, useContext, useLayoutEffect, useMemo, useState } from "react";

/**
 * 主题核心移植自 minimal-ui-kit/material-kit-react (MIT) 的 src/theme/，
 * 适配 MUI 6 CSS 变量模式 + MockX 的明暗双模式。
 */

const STORAGE_KEY = "mockx_color_mode";

interface ColorModeValue {
  mode: PaletteMode;
  toggleColorMode: () => void;
}

const ColorModeContext = createContext<ColorModeValue | undefined>(undefined);

const initialMode = (): PaletteMode => {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (saved === "light" || saved === "dark") return saved;
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
};

const varAlpha = (color: string, a: number) => {
  const r = parseInt(color.slice(1, 3), 16);
  const g = parseInt(color.slice(3, 5), 16);
  const b = parseInt(color.slice(5, 7), 16);
  return `rgba(${r},${g},${b},${a})`;
};

/** minimal theme-config.ts palette（免费版原色） */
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

const darkGrey = {
  50: "#171A20",
  100: "#1A1E25",
  200: "#1F242D",
  300: "#2B323E",
  400: "#3B4453",
  500: "#5C697A",
  600: "#8895A7",
  700: "#B0BAC8",
  800: "#D6DCE5",
  900: "#EEF1F5",
};

/** minimal 主色（minimals.cc 实测 #00A76F 绿）。深色模式反转明度以保持对比。 */
const primaryLight = { lighter: "#C8FACD", light: "#5BE49B", main: "#00A76F", dark: "#007B55", darker: "#005249" };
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

/** minimal typography.ts：双字体 + 响应式 h1-h3 + fontWeightSemiBold */
const FONT_PRIMARY = '"Public Sans Variable", "Public Sans", "DM Sans Variable", Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';
const FONT_SECONDARY = '"Public Sans Variable", "Public Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif';

const pxToRem = (px: number, base = 16) => `${px / base}rem`;

const makeTheme = (mode: PaletteMode) => {
  const dark = mode === "dark";
  const g = dark ? darkGrey : lightGrey;
  const p = dark ? { lighter: "#072E22", light: "#007B55", main: "#5BE49B", dark: "#5BE49B", darker: "#C8FACD" } : primaryLight;
  const s = dark ? { lighter: "#27097A", light: "#5119B7", main: "#C684FF", dark: "#C684FF", darker: "#EFD6FF" } : secondaryLight;

  return createTheme({
    palette: {
      mode,
      primary: { ...p, contrastText: dark ? "#005249" : "#FFFFFF" },
      secondary: { ...s, contrastText: dark ? "#27097A" : "#FFFFFF" },
      info: { main: dark ? "#61F3F3" : infoColor.main, dark: infoColor.dark, light: infoColor.lighter, contrastText: "#FFFFFF" },
      success: { main: dark ? "#77ED8B" : successColor.main, dark: successColor.dark, light: successColor.lighter, contrastText: "#ffffff" },
      warning: { main: dark ? "#FFD666" : warningColor.main, dark: warningColor.dark, light: warningColor.lighter, contrastText: dark ? darkGrey[800] : "#1C252E" },
      error: { main: dark ? "#FFAC82" : errorColor.main, dark: errorColor.dark, light: errorColor.lighter, contrastText: "#FFFFFF" },
      background: { default: dark ? darkGrey[100] : lightGrey[100], paper: dark ? darkGrey[50] : "#FFFFFF" },
      text: { primary: dark ? darkGrey[900] : lightGrey[800], secondary: dark ? darkGrey[600] : lightGrey[600], disabled: dark ? darkGrey[500] : lightGrey[500] },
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
      h1: { fontFamily: FONT_SECONDARY, fontWeight: 800, lineHeight: 80 / 64, fontSize: pxToRem(40),
        "@media (min-width: 600px)": { fontSize: pxToRem(52) },
        "@media (min-width: 900px)": { fontSize: pxToRem(58) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(64) } },
      h2: { fontFamily: FONT_SECONDARY, fontWeight: 800, lineHeight: 64 / 48, fontSize: pxToRem(32),
        "@media (min-width: 600px)": { fontSize: pxToRem(40) },
        "@media (min-width: 900px)": { fontSize: pxToRem(44) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(48) } },
      h3: { fontFamily: FONT_SECONDARY, fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(24),
        "@media (min-width: 600px)": { fontSize: pxToRem(26) },
        "@media (min-width: 900px)": { fontSize: pxToRem(30) },
        "@media (min-width: 1200px)": { fontSize: pxToRem(32) } },
      h4: { fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(20),
        "@media (min-width: 900px)": { fontSize: pxToRem(24) } },
      h5: { fontWeight: 700, lineHeight: 1.5, fontSize: pxToRem(19) },
      h6: { fontWeight: 600, lineHeight: 28 / 18, fontSize: pxToRem(17) },
      subtitle1: { fontWeight: 600, lineHeight: 1.5, fontSize: "1rem" },
      subtitle2: { fontWeight: 600, lineHeight: 22 / 14, fontSize: "0.875rem" },
      body1: { lineHeight: 1.5, fontSize: "1rem" },
      body2: { lineHeight: 22 / 14, fontSize: "0.875rem" },
      caption: { lineHeight: 1.5, fontSize: "0.75rem" },
      overline: { fontWeight: 700, lineHeight: 1.5, fontSize: "0.75rem", textTransform: "uppercase" },
      button: { fontWeight: 700, lineHeight: 24 / 14, fontSize: "0.875rem", textTransform: "unset" },
    },
    components: {
      /** minimal components.tsx 覆写集合 */
      // 工作表单紧凑档（40px，与工具栏/按钮协调）；登录/注册页显式 size="medium" 保留 56px 大字段档
      MuiTextField: { defaultProps: { size: "small" } },
      MuiButton: {
        defaultProps: { disableElevation: true },
        styleOverrides: {
          root: { minHeight: 40, borderRadius: 8, transition: "background-color 150ms ease, color 150ms ease" },
          contained: { boxShadow: "none", "&:hover": { boxShadow: "none" }, padding: "8px 16px" },
          containedInherit: {
            color: "#FFFFFF",
            backgroundColor: lightGrey[800],
            "&:hover": { color: "#FFFFFF", backgroundColor: lightGrey[900] },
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
            boxShadow: `0 0 2px 0 ${varAlpha(g[500], 0.2)}, 0 12px 24px -4px ${varAlpha(g[500], 0.12)}`,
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
            boxShadow: `-40px 40px 80px -8px ${varAlpha("#000000", 0.24)}`,
          },
        },
      },
      MuiPopover: {
        styleOverrides: { paper: { borderRadius: 1.5 } },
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
      MuiOutlinedInput: {
        styleOverrides: {
          notchedOutline: { borderColor: varAlpha(g[500], 0.2) },
          root: {
            borderRadius: 8,
            transition: "box-shadow 150ms ease",
            "&.Mui-focused": { boxShadow: `0 0 0 3px ${varAlpha(p.main, 0.12)}` },
          },
        },
      },
      MuiInputBase: { styleOverrides: { root: { minHeight: 40 } } },
      MuiMenuItem: { styleOverrides: { root: { fontSize: "0.875rem", lineHeight: "22px" } } },
      MuiLink: { defaultProps: { underline: "hover" } },
      MuiTableCell: {
        styleOverrides: {
          head: {
            fontSize: "0.875rem",
            color: dark ? darkGrey[600] : lightGrey[600],
            fontWeight: 600,
            backgroundColor: dark ? darkGrey[200] : lightGrey[200],
            height: 56,
          },
          body: { height: 69, fontSize: "0.875rem" },
          root: { borderBottomColor: varAlpha(g[500], 0.12), padding: "16px" },
        },
      },
      MuiTableRow: {
        styleOverrides: {
          root: {
            transition: "background-color 120ms ease",
            "&.MuiTableRow-hover:hover": { backgroundColor: varAlpha(g[500], 0.04) },
          },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: { borderRadius: 6, fontWeight: 600 },
          sizeSmall: { height: 22, fontSize: "0.6875rem" },
          /** minimal soft 风格：柔和底色 + 色系文字（替代 MUI 默认实心 pill） */
          colorPrimary: {
            backgroundColor: varAlpha(p.main, dark ? 0.16 : 0.08),
            color: dark ? p.main : primaryLight.dark,
          },
          colorSuccess: {
            backgroundColor: varAlpha(dark ? "#77ED8B" : successColor.main, dark ? 0.16 : 0.08),
            color: dark ? "#77ED8B" : successColor.dark,
          },
          colorWarning: {
            backgroundColor: varAlpha(dark ? "#FFD666" : warningColor.main, dark ? 0.16 : 0.08),
            color: dark ? "#FFD666" : warningColor.dark,
          },
          colorError: {
            backgroundColor: varAlpha(dark ? "#FFAC82" : errorColor.main, dark ? 0.16 : 0.08),
            color: dark ? "#FFAC82" : errorColor.dark,
          },
          colorInfo: {
            backgroundColor: varAlpha(dark ? "#61F3F3" : infoColor.main, dark ? 0.16 : 0.08),
            color: dark ? "#61F3F3" : infoColor.dark,
          },
        },
      },
      MuiAppBar: { styleOverrides: { root: { boxShadow: "none" } } },
      MuiDrawer: { styleOverrides: { paper: { border: "none" } } },
      MuiList: { styleOverrides: { root: { padding: "8px" } } },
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
        defaultProps: { size: "small" },
        styleOverrides: {
          outlined: { "& .MuiOutlinedInput-notchedOutline": { borderColor: varAlpha(g[500], 0.2) } },
        },
      },
      MuiAlert: {
        styleOverrides: {
          standardInfo: { backgroundColor: varAlpha(p.lighter, 0.6), color: dark ? darkGrey[900] : lightGrey[800] },
          outlined: { borderColor: varAlpha(g[500], 0.2) },
        },
      },
      MuiFormControlLabel: { styleOverrides: { label: { fontSize: "0.875rem", lineHeight: "22px" } } },
      MuiBackdrop: {
        styleOverrides: {
          root: { backgroundColor: varAlpha("#141A21", dark ? 0.8 : 0.64) },
          invisible: { background: "transparent" },
        },
      },
    },
  }, zhCN);
};

export function ColorModeProvider({ children }: { children: ReactNode }) {
  const [mode, setMode] = useState<PaletteMode>(initialMode);
  const theme = useMemo(() => makeTheme(mode), [mode]);
  const toggleColorMode = () => setMode((current) => (current === "light" ? "dark" : "light"));

  useLayoutEffect(() => {
    localStorage.setItem(STORAGE_KEY, mode);
    document.documentElement.dataset.colorScheme = mode;
    document.documentElement.style.colorScheme = mode;
  }, [mode]);

  return (
    <ColorModeContext.Provider value={{ mode, toggleColorMode }}>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        {children}
      </ThemeProvider>
    </ColorModeContext.Provider>
  );
}

export function useColorMode() {
  const value = useContext(ColorModeContext);
  if (!value) throw new Error("colorModeProvider is required");
  return value;
}

export { varAlpha, FONT_PRIMARY, FONT_SECONDARY };
export type { Theme };
