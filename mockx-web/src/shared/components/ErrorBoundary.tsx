import { Component, ErrorInfo, ReactNode } from "react";
import { Box, Button, Paper, Stack, Typography } from "@mui/material";
import { translate } from "../../i18n";
import { Logo } from "../../components/Minimal";

interface ErrorBoundaryProps {
  children: ReactNode;
}

interface ErrorBoundaryState {
  error: Error | undefined;
}

/**
 * 路由级错误边界（2026-11 规范整改 A1）：包住 App 的路由出口，
 * 渲染异常时展示品牌化兜底页（重试 / 回首页），避免整页白屏。
 * class 组件无法使用 i18n hook，文案走 i18n.tsx 的模块级 translate()。
 */
export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { error: undefined };

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return { error };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    // 保留控制台现场，便于定位路由级渲染异常
    console.error("Uncaught UI error:", error, info.componentStack);
  }

  private readonly retry = () => this.setState({ error: undefined });

  private readonly goHome = () => {
    window.location.assign("/servers");
  };

  render() {
    const { error } = this.state;
    if (error) {
      return (
        <Box sx={{ minHeight: "100vh", display: "grid", placeItems: "center", p: 3, bgcolor: "background.default" }}>
          <Paper variant="outlined" sx={{ p: 5, maxWidth: 460, textAlign: "center" }}>
            <Stack spacing={2} alignItems="center">
              <Logo />
              <Typography variant="h5" fontWeight={700}>{translate("Something went wrong.")}</Typography>
              <Typography variant="body2" color="text.secondary">{translate("Try again in a moment.")}</Typography>
              <Stack direction="row" spacing={1} justifyContent="center">
                <Button variant="outlined" onClick={this.retry}>{translate("Retry")}</Button>
                <Button variant="contained" onClick={this.goHome}>{translate("Back to home")}</Button>
              </Stack>
            </Stack>
          </Paper>
        </Box>
      );
    }
    return this.props.children;
  }
}
