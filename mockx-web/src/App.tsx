import { Route, Routes } from "react-router-dom";
import { Protected } from "./app/Shell";
import ApiKeys from "./features/apiKeys/ApiKeys";
import { UserNew, Users } from "./features/account/Account";
import { AccountSettings } from "./features/account/AccountSettings";
import { AuthPage } from "./features/auth/AuthPage";
import { OidcCallback } from "./features/auth/oidc/OidcCallback";
import { Dashboard } from "./features/dashboard/Dashboard";
import { Conversations } from "./features/conversations/Conversations";
import { EndpointDetail, ServerDetail } from "./features/servers/ServerDetail";
import { Servers } from "./features/servers/Servers";
import { Templates } from "./features/templates/Templates";
import { Roles } from "./features/roles/Roles";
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
        <Route path="/oidc-callback" element={<OidcCallback />} />
        <Route path="/account" element={<Protected><AccountSettings /></Protected>} />
        <Route path="/dashboard" element={<Protected permission="platform:dashboard"><Dashboard /></Protected>} />
        <Route path="/servers" element={<Protected permission="server:list"><Servers /></Protected>} />
        <Route path="/servers/:id" element={<Protected permission="server:detail"><ServerDetail /></Protected>} />
        <Route path="/endpoints/:id" element={<Protected permission="server:detail"><EndpointDetail /></Protected>} />
        {/* 双栏工作台：/conversations 与 /conversations/:id 共用同一实例（:id 即选中项），切换选中不重挂载、列表状态保留 */}
        <Route path="/conversations" element={<Protected permission="conversation:list"><Conversations /></Protected>} />
        <Route path="/conversations/:id" element={<Protected permission="conversation:list"><Conversations /></Protected>} />
        <Route path="/templates" element={<Protected permission="template:list"><Templates /></Protected>} />
        <Route path="/keys" element={<Protected permission="api_key:list"><ApiKeys /></Protected>} />
        <Route path="/requests" element={<Protected permission="request_log:list"><RequestLogs /></Protected>} />
        <Route path="/audit" element={<Protected permission="audit:list"><AuditLogs /></Protected>} />
        <Route path="/users" element={<Protected permission="user:list"><Users /></Protected>} />
        <Route path="/users/new" element={<Protected permission="user:list:create"><UserNew /></Protected>} />
        <Route path="/roles" element={<Protected permission="role:list"><Roles /></Protected>} />
        <Route path="/403" element={<Forbidden />} />
        <Route path="*" element={<NotFound />} />
      </Routes>
    </ErrorBoundary>
  );
}
