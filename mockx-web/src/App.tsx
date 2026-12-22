import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { Box, LinearProgress } from "@mui/material";
import { Protected, RequireAdmin } from "./app/Shell";
// 管理台路由懒加载（HLD §6.12 族·性能感知，2026-12-21 默认方案）：业务用户永不下载管理台 chunk；
// 兜底形态 2026-12-22 统一规范 §3.1 改居中细进度线（minimals 同款）：原 ListSkeleton 与目标页布局无关，帧实测证实为切换闪烁源之一
const AdminDashboardView = lazy(() => import("./admin/AdminDashboardView"));
const AdminAuditView = lazy(() => import("./admin/AdminAuditView"));
const AdminUsersView = lazy(() => import("./admin/AdminUsersView"));
const AdminWorkspacesView = lazy(() => import("./admin/AdminWorkspacesView"));
import AdminSettingsView from "./admin/AdminSettingsView";
import ApiKeys from "./features/apiKeys/ApiKeys";
import { AccountSettings } from "./features/account/AccountSettings";
import { AuthPage } from "./features/auth/AuthPage";

import { Dashboard } from "./features/dashboard/Dashboard";
import { Conversations } from "./features/conversations/Conversations";
import { EndpointDetail, ServerDetail } from "./features/servers/ServerDetail";
import { Servers } from "./features/servers/Servers";
import { Templates } from "./features/templates/Templates";
import { RequestLogs } from "./features/requestLogs/RequestLogs";
import { AuditLogs } from "./features/audit/AuditLogs";
import { ErrorBoundary } from "./shared/components/ErrorBoundary";
import { NotFound } from "./shared/components/NotFound";
import { Forbidden } from "./shared/components/Forbidden";

/** 路由级加载兜底（统一规范 §3.1，2026-12-22）：minimals 同款居中细进度线——外壳保持不动，内容区短暂让位，绝不闪与目标页无关的骨架。 */
function RouteFallback() {
  return (
    <Box sx={{ display: "flex", alignItems: "center", justifyContent: "center", py: 10 }}>
      <LinearProgress sx={{ width: 1, maxWidth: 320 }} />
    </Box>
  );
}

export default function App() {
  return (
    // 路由级兜底：任一路由渲染异常时展示品牌化错误页，避免整页白屏
    <ErrorBoundary>
      <Suspense fallback={<RouteFallback />}>
      <Routes>
        <Route path="/login" element={<AuthPage />} />
        <Route path="/register" element={<AuthPage mode="register" />} />

        {/* 根路由兜底：logo 链接 / ——登录后回仪表盘，未登录由 Protected 转登录（此前无 / 路由恒落 NotFound） */}
        <Route path="/" element={<Protected><Navigate to="/dashboard" replace /></Protected>} />

        {/* R1' 合表（同页形态）：管理视图融入主 Shell——侧栏「管理」组按 role 显隐，路由级 RequireAdmin 守卫 */}
        <Route path="/admin" element={<RequireAdmin><Navigate to="/admin/dashboard" replace /></RequireAdmin>} />
        <Route path="/admin/dashboard" element={<RequireAdmin><Protected><AdminDashboardView /></Protected></RequireAdmin>} />
        <Route path="/admin/audit" element={<RequireAdmin><Protected><AdminAuditView /></Protected></RequireAdmin>} />
               <Route path="/admin/settings" element={<RequireAdmin><Protected><AdminSettingsView /></Protected></RequireAdmin>} />
        <Route path="/admin/users" element={<RequireAdmin><Protected><AdminUsersView /></Protected></RequireAdmin>} />
        <Route path="/admin/workspaces" element={<RequireAdmin><Protected><AdminWorkspacesView /></Protected></RequireAdmin>} />

        <Route path="/account" element={<Protected><AccountSettings /></Protected>} />
        <Route path="/dashboard" element={<Protected><Dashboard /></Protected>} />
        <Route path="/servers" element={<Protected><Servers /></Protected>} />
        <Route path="/servers/:id" element={<Protected><ServerDetail /></Protected>} />
        <Route path="/endpoints/:id" element={<Protected><EndpointDetail /></Protected>} />
        {/* 双栏工作台：/conversations 与 /conversations/:id 共用同一实例（:id 即选中项），切换选中不重挂载、列表状态保留 */}
        <Route path="/conversations" element={<Protected><Conversations /></Protected>} />
        <Route path="/conversations/:id" element={<Protected><Conversations /></Protected>} />
        <Route path="/templates" element={<Protected><Templates /></Protected>} />
        <Route path="/keys" element={<Protected><ApiKeys /></Protected>} />
        <Route path="/requests" element={<Protected><RequestLogs /></Protected>} />
        <Route path="/audit" element={<Protected><AuditLogs /></Protected>} />
        <Route path="/403" element={<Forbidden />} />
        <Route path="*" element={<NotFound />} />
      </Routes>
      </Suspense>
    </ErrorBoundary>
  );
}
