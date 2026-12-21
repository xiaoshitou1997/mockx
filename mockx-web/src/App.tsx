import { Navigate, Route, Routes } from "react-router-dom";
import { Protected, RequireAdmin } from "./app/Shell";
import AdminDashboardView from "./admin/AdminDashboardView";
import AdminAuditView from "./admin/AdminAuditView";
import AdminAnnouncementsView from "./admin/AdminAnnouncementsView";
import AdminUsersView from "./admin/AdminUsersView";
import AdminWorkspacesView from "./admin/AdminWorkspacesView";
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

export default function App() {
  return (
    // 路由级兜底：任一路由渲染异常时展示品牌化错误页，避免整页白屏
    <ErrorBoundary>
      <Routes>
        <Route path="/login" element={<AuthPage />} />
        <Route path="/register" element={<AuthPage mode="register" />} />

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
    </ErrorBoundary>
  );
}
