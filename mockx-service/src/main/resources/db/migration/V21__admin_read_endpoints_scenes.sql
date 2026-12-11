-- ADMIN（纯管理角色，2026-09-20 裁决：运营管理 + 业务配置只读浏览）补齐业务配置只读面：
-- 服务器详情页（server:detail 已授予）内嵌端点列表需 endpoint:page，端点详情页内嵌场景列表需 scene:page。
-- 此前 admin 打开详情页时列表 403 单点失败拖垮整页加载（2026-12-12 实证）。写权限仍不授予。
insert into role_permissions (permission_id, role_id)
select p.id, r.id from permissions p join roles r on r.name = 'ADMIN'
 where p.code in ('endpoint:page', 'scene:page')
on conflict do nothing;
