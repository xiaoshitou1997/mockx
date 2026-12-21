import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { Protected, RequireAdmin } from "./app/Shell";
// 管理台路由懒加载（HLD §6.12 族·性能感知，2026-12-21 默认方案）：业务用户永不下载管理台 chunk；顶部进度条不做（本地路由极快，骨架兜底）
const AdminDashboardView = lazy(() => import("./admin/AdminDashboardView"));
const AdminAuditView = lazy(() => import("./admin/AdminAuditView"));
const AdminAnnouncementsView = lazy(() => import("./admin/AdminAnnouncementsView"));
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
import { ListSkeleton } from "./shared/components/ListSkeleton";
import { NotFound } from "./shared/components/NotFound";
import { Forbidden } from "./shared/components/Forbidden";

export default function App() {
  return (
    // 路由级兜底：任一路由渲染异常时展示品牌化错误页，避免整页白屏
    <ErrorBoundary>
      <Suspense fallback={<ListSkeleton rows={6} />}>
      <Routes>
        <Route path="/login" element={<AuthPage />} />
        <Route path="/register" element={<AuthPage mode="register" />} />

        {/* 根路由兜底：logo 链接 / ——登录后回仪表盘，未登录由 Protected 转登录（此前无 / 路由恒落 NotFound） */}
        <Route path="/" element={<Protected><Navigate to="/dashboard" replace /></Protected>} />

        {/* R1' 合表（同页形态）：管理视图融入主 Shell——侧栏「管理」组按 role 显隐，路由级 RequireAdmin 守卫 */}
        <Route path="/admin" element={<RequireAdmin><Navigate to="/admin/dashboard" replace /></RequireAdmin>} />
        <Route path="/admin/dashboard" element={<RequireAdmin><Protected><AdminDashboardView /></Protected></RequireAdmin>} />
        <Route path="/admin/audit" element={<RequireAdmin><Protected><AdminAuditView /></Protected></RequireAdmin>} />
        <Route path="/admin/announcements" element={<RequireAdmin><Protected><AdminAnnouncementsView /></Protected></RequireAdmin>} />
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
