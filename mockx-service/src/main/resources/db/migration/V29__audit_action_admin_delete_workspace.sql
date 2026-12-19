-- 管理域动作扩域（2026-12-19 深度缺口批）：工作区监管新增 ADMIN_DELETE_WORKSPACE，重建 ck_audit_logs_action
alter table audit_logs drop constraint if exists ck_audit_logs_action;
alter table audit_logs add constraint ck_audit_logs_action check (action in ('CREATE','UPDATE','START','STOP','RESTART','DELETE','ADMIN_TRANSFER_WORKSPACE','ADMIN_UPSERT_ANNOUNCEMENT','ADMIN_DELETE_ANNOUNCEMENT','ADMIN_DELETE_WORKSPACE'));
