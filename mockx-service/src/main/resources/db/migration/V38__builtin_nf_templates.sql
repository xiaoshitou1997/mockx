-- V38: 内建模板按用户生产语境重造（2026-12-24 用户令：BSF/DRA/AAA/HSS 要满足日常常用）
-- 依据：es-chinamobile / es-chinaunicom / es-saas 三项目实证（agent 侦察报告）
--   BSF = GBA Bootstrapping Server Function（TS 33.220，SOAP BIR→BIA，POST /v1/bsf/bir + 测试辅助 GET /v1/bsf/getAuthorizationHeader）
--   AAA = SWm（App-Id 16777264）：DER/DEA(268) 两步 EAP-AKA + STR/STA(275) 注销；Result-Code 1001/2001/4001/5001
--   HSS = SWx（App-Id 16777265）：MAR/MAA(303) 认证向量（SIP-Auth-Data-Item 612）+ SAR/SAA(301) 签约/去注册 + PPR/PIA(305)
--   DRA = RFC 6733 路由仿真：CER/CEA(257)、DWR/DWA(280)、MAR/SAR 聚合应答样例（主备链路演练）
-- 退役旧内建五个（S6a 方向与 REST 猜测版，三项目均无 S6a/Cx/Sh 实用）：3A 认证授权计费 / Diameter EAP AAA 认证 /
--   Diameter Gy 在线计费 / DRA 双信令认证 / GBA BSF Bootstrapping。servers.source_template_id 无 FK，悬挂无害。
-- 幂等口径同 V15：headers/endpoints/scenes 全部 where not exists 守卫；JSON 列为 compact canonical 形态。
set local lock_timeout = '5s';

-- 1) 退役旧内建五个
DELETE FROM template_scenes WHERE template_endpoint_id IN (
  SELECT e.id FROM template_endpoints e JOIN templates t ON t.id = e.template_id
  WHERE t.scope = 'SYSTEM' AND t.name IN ('3A 认证授权计费','Diameter EAP AAA 认证','Diameter Gy 在线计费','DRA 双信令认证','GBA BSF Bootstrapping'));
DELETE FROM template_endpoints WHERE template_id IN (
  SELECT id FROM templates WHERE scope = 'SYSTEM'
    AND name IN ('3A 认证授权计费','Diameter EAP AAA 认证','Diameter Gy 在线计费','DRA 双信令认证','GBA BSF Bootstrapping'));
DELETE FROM templates WHERE scope = 'SYSTEM'
  AND name IN ('3A 认证授权计费','Diameter EAP AAA 认证','Diameter Gy 在线计费','DRA 双信令认证','GBA BSF Bootstrapping');

-- 2) 模板头（幂等）
insert into templates (name, description, protocol, category, version, host, port, scope, source, panels_json, created_at, updated_at)
select v.name, v.description, v.protocol, v.category, v.version, v.host, v.port, 'SYSTEM', 'BUILTIN', null, localtimestamp, localtimestamp
  from (values
    ('BSF GBA 引导', '3GPP GBA Bootstrapping Server Function mock（TS 33.220，与 es-* 项目 BSF 对接形状一致）：NAF POST /v1/bsf/bir 发 BIR，按 gbaUAware 返回 GBA_ME（meKeyMaterial）/GBA_U（uiccKeyMaterial）BIA，btid-error 触发 SOAP Fault；附测试辅助 GET /v1/bsf/getAuthorizationHeader（Digest challenge 头）。', 'HTTP', 'Telecom', '2.0', '0.0.0.0', 8083, null),
    ('AAA SWm EAP-AKA', '3GPP SWm（App-Id 16777264）EAP-AKA 鉴权 mock：DER/DEA（cmd=268）两步握手——首步无 State 返回 Result-Code 1001 + EAP-Payload Challenge + State；二步带 State 返回 2001 + 3GPP-MSISDN；User-Name 以 reject. / unknown. 开头分别触发 4001 拒绝 / 5001 用户未知；STR/STA（cmd=275）注销清理并落认证历史。AVP 形状对齐 DiamClient（User-Name/EAP-Payload 462/Calling-Station-Id 31/RAT-Type 1032/State 24）。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3868, null),
    ('HSS SWx 认证向量', '3GPP SWx（App-Id 16777265）HSS mock：MAR/MAA（cmd=303）按 SIP-Number-Auth-Items（缺省 1，上限 5）生成 EAP-AKA 认证向量组（SIP-Authenticate=RAND||AUTN、SIP-Authorization=XRES、CK/IK），IMSI 以 unknown 开头返回 5001；SAR/SAA（cmd=301）FIRST_REGISTRATION 返回 Non-3GPP-User-Data（Subscription-Id E164 MSISDN）+ 3GPP-MSISDN，USER_DEREGISTRATION(5) 清注册；PPR/PIA（cmd=305）签约推送应答。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3869, null),
    ('DRA 路由仿真', 'Diameter Routing Agent 仿真（RFC 6733）：CER/CEA（cmd=257）能力交换、DWR/DWA（cmd=280）设备看门狗（30s 周期，落心跳历史）、MAR/SAR（303/301，App-Id 16777265）聚合应答样例——覆盖 Diameter 客户端经 DRA 路由的链路联通、看门狗保活与主备切换演练。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3867, null)
  ) as v(name, description, protocol, category, version, host, port, panels_json)
where not exists (select 1 from templates t where t.scope = 'SYSTEM' and t.name = v.name);

-- 3) 端点（幂等：模板无端点行才插，V15 同款守卫）
insert into template_endpoints (template_id, name, sort_order, route, request_schema, response_schema,
                                response_mode, script_language, script_content, created_at, updated_at)
select t.id, v.endpoint_name, v.sort_order, v.route, v.request_schema, v.response_schema,
       v.response_mode, v.script_language, v.script_content, localtimestamp, localtimestamp
  from templates t
  join (values
    ('BSF GBA 引导', 'BIR Bootstrapping Info Request', 0, '{"method":"POST","path":"/v1/bsf/bir"}', '{"headers":[{"name":"Content-Type","required":true,"type":"string"}]}', null, 'SCENE', null, null),
    ('BSF GBA 引导', 'Get Authorization Header', 1, '{"method":"GET","path":"/v1/bsf/getAuthorizationHeader"}', null, null, 'SCENE', null, null),
    ('AAA SWm EAP-AKA', 'Diameter-EAP-Request (DER/DEA)', 0, '{"application_id":16777264,"command_code":268}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
var user = avps[''User-Name''] || '''';
var state = avps[''State''];
var challenge = ''''AXcARBcBAAABBQAAABQKi2F+p4EXEIXIVs51oQIFAAAA0Ujxz14AANZQb8iLi3prCwUAABlJyDqDzGYXC6CVzvSONkQ='''';
if (user.indexOf(''''reject.'''') === 0) {
  response = { ''''Result-Code'''': 4001, avps: { ''''Session-Id'''': sid, ''''Error-Message'''': ''''auth rejected'''' } };
} else if (user.indexOf(''''unknown.'''') === 0) {
  response = { ''''Result-Code'''': 5001, avps: { ''''Session-Id'''': sid } };
} else if (!state) {
  var st = ''''st-'''' + Math.random().toString(36).slice(2, 10);
  cache.put(''''swm:'''' + sid, { user: user, state: st, step: 1 }, 600);
  response = { ''''Result-Code'''': 1001, avps: { ''''Session-Id'''': sid, ''''State'''': st, ''''EAP-Payload'''': challenge } };
} else {
  var sess = cache.get(''''swm:'''' + sid);
  var digits = user.replace(/[^0-9]/g, '''''''');
  var msisdn = digits.length >= 11 ? ''''86'''' + digits.slice(-11) : ''''8613800138000'''';
  store.insert(''''swm_auth_history'''', { sessionId: sid, user: user, result: ''''SUCCESS'''', at: Date.now() });
  response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid, ''''3GPP-MSISDN'''': msisdn } };
}'),
    ('AAA SWm EAP-AKA', 'Session-Termination-Request (STR/STA)', 1, '{"application_id":16777264,"command_code":275}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
cache.remove(''''swm:'''' + sid);
store.insert(''''swm_auth_history'''', { sessionId: sid, event: ''''LOGOUT'''', at: Date.now() });
response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid } };'),
    ('HSS SWx 认证向量', 'Multimedia-Auth-Request (MAR/MAA)', 0, '{"application_id":16777265,"command_code":303}', null, null, 'SCRIPT', 'javascript',
     'function hex(n) { var s = ''''''''; for (var i = 0; i < n; i++) { s += ''''0123456789abcdef''''[Math.floor(Math.random() * 16)]; } return s; }
var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
var imsi = avps[''User-Name''] || '''''''';
if (imsi.indexOf(''''unknown'''') === 0) {
  response = { ''''Result-Code'''': 5001, avps: { ''''Session-Id'''': sid, ''''Experimental-Result-Code'''': 5001 } };
} else {
  var n = Number(avps[''SIP-Number-Auth-Items''] || 1);
  if (!(n >= 1 && n <= 5)) n = 1;
  var items = [];
  for (var i = 0; i < n; i++) {
    items.push({
      ''''SIP-Item-Number'''': i + 1,
      ''''SIP-Authentication-Scheme'''': ''''EAP-AKA'''',
      ''''SIP-Authenticate'''': hex(16) + hex(16),
      ''''SIP-Authorization'''': hex(16),
      ''''SIP-Confidentiality-Key'''': hex(16),
      ''''SIP-Integrity-Key'''': hex(16)
    });
  }
  cache.put(''''swx:'''' + imsi, { items: items, at: Date.now() }, 3600);
  response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid, ''''SIP-Number-Auth-Items'''': n, ''''SIP-Auth-Data-Item'''': items } };
}'),
    ('HSS SWx 认证向量', 'Server-Assignment-Request (SAR/SAA)', 1, '{"application_id":16777265,"command_code":301}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
var imsi = avps[''User-Name''] || '''''''';
var sat = Number(avps[''Server-Assignment-Type''] || 1);
if (sat === 5) {
  cache.remove(''''swx:'''' + imsi);
  store.insert(''''swx_reg_history'''', { imsi: imsi, event: ''''USER_DEREGISTRATION'''', at: Date.now() });
  response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid } };
} else {
  store.insert(''''swx_reg_history'''', { imsi: imsi, event: ''''FIRST_REGISTRATION'''', at: Date.now() });
  response = { ''''Result-Code'''': 2001, avps: {
    ''''Session-Id'''': sid,
    ''''Non-3GPP-User-Data'''': { ''''Subscription-Id'''': { ''''Subscription-Id-Type'''': 0, ''''Subscription-Id-Data'''': ''''+8613800138000'''' } },
    ''''3GPP-MSISDN'''': ''''8613800138000''''
  } };
}'),
    ('HSS SWx 认证向量', 'Push-Profile-Request (PPR/PIA)', 2, '{"application_id":16777265,"command_code":305}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
store.insert(''''swx_reg_history'''', { sessionId: sid, event: ''''PROFILE_PUSH'''', at: Date.now() });
response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid } };'),
    ('DRA 路由仿真', 'Capabilities-Exchange (CER/CEA)', 0, '{"application_id":0,"command_code":257}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
store.insert(''''dra_link_history'''', { event: ''''CER'''', originHost: avps[''Origin-Host''] || '''''''', at: Date.now() });
response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid, ''''Auth-Application-Id'''': 16777264, ''''Vendor-Specific-Application-Id'''': { ''''Vendor-Id'''': 10415, ''''Auth-Application-Id'''': 16777265 } } };'),
    ('DRA 路由仿真', 'Device-Watchdog (DWR/DWA)', 1, '{"application_id":0,"command_code":280}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
store.insert(''''dra_link_history'''', { event: ''''DWR'''', originHost: avps[''Origin-Host''] || '''''''', at: Date.now() });
response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid } };'),
    ('DRA 路由仿真', 'MAR 聚合应答（经路由落地）', 2, '{"application_id":16777265,"command_code":303}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
response = { ''''Result-Code'''': 2001, avps: {
  ''''Session-Id'''': sid,
  ''''SIP-Number-Auth-Items'''': 1,
  ''''SIP-Auth-Data-Item'''': { ''''SIP-Item-Number'''': 1, ''''SIP-Authentication-Scheme'''': ''''EAP-AKA'''', ''''SIP-Authenticate'''': ''''0123456789abcdef0123456789abcdef'''', ''''SIP-Authorization'''': ''''fedcba9876543210'''', ''''SIP-Confidentiality-Key'''': ''''0011223344556677'''', ''''SIP-Integrity-Key'''': ''''8899aabbccddeeff'''' }
} };'),
    ('DRA 路由仿真', 'SAR 聚合应答（经路由落地）', 3, '{"application_id":16777265,"command_code":301}', null, null, 'SCRIPT', 'javascript',
     'var avps = request.avps || {};
var sid = avps[''Session-Id''] || request.session_id || ''unknown'';
response = { ''''Result-Code'''': 2001, avps: { ''''Session-Id'''': sid, ''''3GPP-MSISDN'''': ''''8613800138000'''' } };')
  ) as v(template_name, endpoint_name, sort_order, route, request_schema, response_schema, response_mode, script_language, script_content)
  on t.name = v.template_name
where t.scope = 'SYSTEM'
  and not exists (select 1 from template_endpoints e where e.template_id = t.id);

-- 4) 场景（幂等：端点无场景行才插；BSF 沿用 V15 已验证 BIA XML 形状，日期刷新至 2026/2027）
insert into template_scenes (template_endpoint_id, name, sort_order, priority, match_condition, response_payload,
                             created_at, updated_at)
select e.id, v.name, v.sort_order, v.priority, v.match_condition, v.response_payload, localtimestamp, localtimestamp
  from templates t
  join template_endpoints e on e.template_id = t.id
  join (values
    ('BSF GBA 引导', 'BIR Bootstrapping Info Request', 'GBA_ME success', 0, 10, '{"body":{"requestBootstrappingInfoRequest":{"gbaUAware":"false"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>123456789012345@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <keyExpiryTime>2027-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2026-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_ME</gbaType>\n      <ussList>\n        <uss>\n          <id>1</id>\n          <type>0</type>\n          <nafGroup>default</nafGroup>\n          <uids>\n            <uid>tel:+8613800138000</uid>\n          </uids>\n          <flags>\n            <flag>0</flag>\n          </flags>\n        </uss>\n      </ussList>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('BSF GBA 引导', 'BIR Bootstrapping Info Request', 'GBA_U success (with uiccKeyMaterial)', 1, 10, '{"body":{"requestBootstrappingInfoRequest":{"gbaUAware":"true"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>123456789012345@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <uiccKeyMaterial>asdMZXRleWFtcGxlMTIzNDU2Nzg5MGFiY2RlZmdoaQ==</uiccKeyMaterial>\n      <keyExpiryTime>2027-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2026-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_U</gbaType>\n      <ussList>\n        <uss>\n          <id>1</id>\n          <type>0</type>\n          <nafGroup>default</nafGroup>\n          <uids>\n            <uid>tel:+8613800138000</uid>\n          </uids>\n          <flags>\n            <flag>0</flag>\n          </flags>\n        </uss>\n      </ussList>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('BSF GBA 引导', 'BIR Bootstrapping Info Request', 'BSF unavailable (SOAP fault)', 2, 5, '{"body":{"requestBootstrappingInfoRequest":{"btid":"btid-error"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <soap:Fault>\n      <faultcode>soap:Server</faultcode>\n      <faultstring>Bootstrapping info not found for btid=btid-error</faultstring>\n    </soap:Fault>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":500}'),
    ('BSF GBA 引导', 'BIR Bootstrapping Info Request', 'default BIA response', 3, 0, '{}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>default@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <keyExpiryTime>2027-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2026-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_ME</gbaType>\n      <ussList/>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('BSF GBA 引导', 'Get Authorization Header', 'default Digest challenge', 0, 0, '{}', '{"body":{"authorization":"Digest username=\"btid@bsf.example.com\", realm=\"3GPP-bootstrapping@naf.mnc000.mcc460.pub.3gppnetwork.org\", nonce=\"mock-nonce-0001\", opaque=\"mock-opaque\", qop=\"auth\"","realm":"3GPP-bootstrapping@naf.mnc000.mcc460.pub.3gppnetwork.org","opaque":"mock-opaque"},"headers":{"Content-Type":"application/json"},"status_code":200}')
  ) as v(template_name, endpoint_name, name, sort_order, priority, match_condition, response_payload)
  on t.name = v.template_name and e.name = v.endpoint_name
where t.scope = 'SYSTEM'
  and not exists (select 1 from template_scenes s where s.template_endpoint_id = e.id);
