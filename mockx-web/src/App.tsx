import { Route, Routes } from "react-router-dom";
import { Protected } from "./app/Shell";
import AdminApp from "./admin/AdminApp";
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

        {/* R1' 合表：管理台并入主 SPA——/admin 前端路由（组件内按 role ∈ SUPER/OPS/AUDITOR 守卫） */}
        <Route path="/admin" element={<AdminApp />} />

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
