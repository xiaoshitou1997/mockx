package io.mockx.enums;

/**
 * Atomic permission identifiers. Each value = one operation = one API + one UI entry point.
 * Shared by frontend and backend: the backend intercepts with @RequirePermission, the frontend controls the UI via usePermission().
 */
public enum Permission {

    // --- User management ---
    USER_VIEW,            // GET /api/users (paginated list)  -> User management menu
    USER_CREATE,          // POST /api/users                  -> "Add user" button
    USER_UPDATE,          // PUT /api/users/{id}              -> "Edit" button
    USER_DISABLE,         // PUT /api/users/{id}/status       -> "Enable/Disable" button
    USER_RESET_PASSWORD,  // PUT /api/users/{id}/password     -> "Reset password" button
    ROLE_VIEW,            // GET /api/roles                  -> Role permissions menu
    ROLE_UPDATE,          // PUT /api/roles/{id}/permissions  -> Save role permissions

    // --- Platform management ---
    DASHBOARD_ADMIN,      // GET /api/dashboard/admin         -> Platform dashboard (admins only)
    SERVER_VIEW_ALL,      // GET /api/servers (cross-workspace) -> Admin views all Servers
    DIAMETER_DICT_MANAGE, // POST /api/diameter/dictionary    -> AVP dictionary registration

    // --- Server management ---
    SERVER_LIST,          // GET /api/servers (own)           -> Server management menu
    SERVER_VIEW,          // GET /api/servers/{id}            -> Server detail page
    SERVER_CREATE,        // POST /api/servers                -> "New Server" button
    SERVER_UPDATE,        // PUT /api/servers/{id}            -> "Edit" button
    SERVER_DELETE,        // DELETE /api/servers/{id}         -> "Delete" button
    SERVER_START_STOP,    // POST /api/servers/{id}/start|stop -> "Start/Stop" button
    SERVER_CLONE,         // POST /api/servers/{id}/clone     -> "Clone" button
    SERVER_EXPORT,        // GET /api/servers/{id}/export     -> "Export" button
    SERVER_IMPORT,        // POST /api/servers/import         -> "Import" button

    // --- Endpoint / Scene ---
    ENDPOINT_MANAGE,      // POST/PUT/DELETE /api/endpoints   -> Endpoint CRUD buttons
    SCENE_MANAGE,         // POST/PUT/DELETE /api/scenes      -> Scene CRUD buttons

    // --- Workspace ---
    WORKSPACE_CREATE,     // POST /api/workspaces             -> "New Workspace" button
    WORKSPACE_RENAME,     // PUT /api/workspaces/{id}         -> "Rename" button
    WORKSPACE_TRANSFER,   // POST /api/workspaces/{id}/transfer -> "Transfer" button
    WORKSPACE_DELETE,     // DELETE /api/workspaces/{id}      -> "Delete Workspace" button
    WORKSPACE_MANAGE_MEMBERS, // POST/DELETE /api/workspaces/{id}/members -> Member management button

    // --- Conversations ---
    CONVERSATION_CREATE,  // POST /api/servers/{id}/conversations -> "New conversation" button
    CONVERSATION_VIEW,    // GET /api/conversations           -> Conversation list page

    // --- Templates ---
    TEMPLATE_VIEW,        // GET /api/templates               -> Template management menu
    TEMPLATE_INSTANTIATE, // POST /api/templates/{id}/instantiate -> "Instantiate" button
    TEMPLATE_IMPORT,      // POST /api/templates/import       -> "Import" button
    TEMPLATE_DELETE,      // DELETE /api/templates/{id}       -> "Delete" button

    // --- Request logs ---
    REQUEST_LOG_VIEW,     // GET /api/servers/{id}/requests   -> Request log tab
    AUDIT_VIEW,           // GET /api/audit-logs              -> Workspace audit log

    // --- Other ---
    API_KEY_MANAGE,       // POST/GET/DELETE /api/api-keys    -> API Key management
    SCRIPT_VIEW,          // GET /api/scripts/languages       -> Script language list
    LLM_VIEW,             // GET /api/llm/capabilities        -> LLM capability query
}
