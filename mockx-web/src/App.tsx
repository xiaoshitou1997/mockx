import { Navigate, Route, Routes } from "react-router-dom";
import { Protected } from "./app/Shell";
import ApiKeys from "./features/apiKeys/ApiKeys";
import { Users } from "./features/account/Account";
import { AuthPage } from "./features/auth/AuthPage";
import { Dashboard } from "./features/dashboard/Dashboard";
import { Conversations, ConversationDetail } from "./features/conversations/Conversations";
import { EndpointDetail, ServerDetail } from "./features/servers/ServerDetail";
import { Servers } from "./features/servers/Servers";
import { Templates } from "./features/templates/Templates";
import { Roles } from "./features/roles/Roles";
import { RequestLogs } from "./features/requestLogs/RequestLogs";
import { AuditLogs } from "./features/audit/AuditLogs";

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<AuthPage />} />
      <Route path="/oidc-callback" element={<OidcCallback />} />
      <Route path="/register" element={<AuthPage register />} />
      <Route path="/dashboard" element={<Protected permission="SERVER_LIST"><Dashboard /></Protected>} />
      <Route path="/servers" element={<Protected permission="SERVER_LIST"><Servers /></Protected>} />
      <Route path="/servers/:id" element={<Protected permission="SERVER_VIEW"><ServerDetail /></Protected>} />
      <Route path="/endpoints/:id" element={<Protected permission="SERVER_VIEW"><EndpointDetail /></Protected>} />
      <Route path="/conversations" element={<Protected permission="CONVERSATION_VIEW"><Conversations /></Protected>} />
      <Route path="/conversations/:id" element={<Protected permission="CONVERSATION_VIEW"><ConversationDetail /></Protected>} />
      <Route path="/templates" element={<Protected permission="TEMPLATE_VIEW"><Templates /></Protected>} />
      <Route path="/keys" element={<Protected permission="API_KEY_MANAGE"><ApiKeys /></Protected>} />
      <Route path="/requests" element={<Protected permission="REQUEST_LOG_VIEW"><RequestLogs /></Protected>} />
      <Route path="/audit" element={<Protected permission="AUDIT_VIEW"><AuditLogs /></Protected>} />
      <Route path="/users" element={<Protected permission="USER_VIEW"><Users /></Protected>} />
      <Route path="/roles" element={<Protected permission="ROLE_VIEW"><Roles /></Protected>} />
      <Route path="*" element={<Navigate to="/servers" replace />} />
    </Routes>
  );
}
