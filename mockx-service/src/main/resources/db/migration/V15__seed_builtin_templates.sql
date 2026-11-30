-- V15: versioned seed data for the 11 built-in template definitions (templates + endpoints + scenes).
--
-- The former TemplateSeeder ApplicationRunner and classpath:templates/*.json resources are removed: built-in
-- templates are structural seed data and ship as idempotent migration upserts, like the permission tree (V11).
-- Guarded by "where not exists" on (name, scope='SYSTEM'): an existing built-in row (e.g. seeded by the old
-- runner) is left untouched, and so are its endpoints/scenes. New additions ship as new appended scripts.
-- JSON columns carry the same canonical form JsonMapConverter writes (compact, key-sorted).

set local lock_timeout = '5s';

-- 1) Template headers.
insert into templates (name, description, protocol, category, version, host, port, scope, source, panels_json, created_at, updated_at)
select v.name, v.description, v.protocol, v.category, v.version, v.host, v.port, 'SYSTEM', 'BUILTIN', v.panels_json,
       localtimestamp, localtimestamp
  from (values
    ('3A 认证授权计费', '外部 3A/AAA REST 网关 mock：认证签发会话令牌，授权返回策略，计费支持开始、更新和结束，使用 cache/store 关联会话。', 'HTTP', 'Telecom', '1.0', '0.0.0.0', 8087, null),
    ('CoAP 传感器', '受限设备 CoAP 传感器 mock：读取温湿度、更新采样配置、执行控制命令，使用状态存储关联请求。', 'COAP', 'IoT', '1.0', '0.0.0.0', 5683, null),
    ('Diameter EAP AAA 认证', 'Diameter EAP AAA 服务端模板：处理 DER/DEA（Diameter-EAP-Request/Answer，cmd=268）与 STR/STA（Session-Termination-Request/Answer，cmd=275），Application-Id = 16777264。DER 按 User-Name 维护认证会话，默认接受认证；以 reject. 开头的用户名返回认证拒绝。STR 幂等清理会话，适用于主备 HSS/DRA 切换场景。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3868, '[{"metric":"count","source":{"prefix":"eap:","type":"cache"},"title":"活跃 EAP 会话","type":"stat","unit":"个"},{"metric":"count","source":{"collection":"eap_auth_history","type":"store"},"title":"认证历史","type":"stat","unit":"条"},{"columns":[{"from":"key","label":"Session-Id"},{"from":"value.userName","label":"用户"},{"from":"value.stationId","label":"接入点"},{"from":"ttlSeconds","label":"剩余 TTL","type":"duration"}],"source":{"prefix":"eap:","type":"cache"},"title":"当前认证会话","type":"table"},{"columns":[{"from":"sessionId","label":"Session-Id"},{"from":"userName","label":"用户"},{"from":"event","label":"事件"},{"from":"result","label":"结果"},{"from":"createdAt","label":"时间","type":"datetime"}],"source":{"collection":"eap_auth_history","type":"store"},"title":"认证与注销记录","type":"table"}]'),
    ('Diameter Gy 在线计费', 'Gy CCR/CCA 在线计费 mock：INITIAL 下发额度，UPDATE 消耗额度并续期，TERMINATION 结束会话；测试号码可模拟余额不足。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3869, null),
    ('DRA 双信令认证', '3GPP S6a 接口的双信令认证流程（mock）：1) AIR/ALA（Authentication-Info-Request，cmd=318）按 IMSI 生成认证向量 RAND/AUTN/XRES 并存入 cache；2) ULR/ULA（Update-Location-Request，cmd=316）校验 IMSI 是否已完成鉴权，返回 Result-Code 2001 或 4181。Application-Id = 16777251（3GPP S6a）。展示了 Diameter 协议下跨信令的 cache 联动。', 'DIAMETER', 'Telecom', '1.0', '0.0.0.0', 3868, '[{"metric":"count","source":{"prefix":"auth:","type":"cache"},"title":"进行中的认证","type":"stat","unit":"个会话"},{"metric":"count","source":{"collection":"auth_history","type":"store"},"title":"历史认证","type":"stat","unit":"次"},{"columns":[{"from":"key","label":"Session-Id"},{"from":"value.imsi","label":"IMSI"},{"from":"ttlSeconds","label":"剩余 TTL","type":"duration"}],"source":{"prefix":"auth:","type":"cache"},"title":"当前认证上下文","type":"table"},{"columns":[{"from":"imsi","label":"IMSI"},{"from":"result","label":"结果"},{"from":"createdAt","label":"时间","type":"datetime"}],"source":{"collection":"auth_history","type":"store"},"title":"认证历史","type":"table"}]'),
    ('Echo API', '回显请求的 HTTP 服务。GET /echo 原样返回查询参数，POST /echo 原样返回请求体。适合调试和演示。', 'HTTP', 'Utility', '1.0', '0.0.0.0', 8090, null),
    ('GAT1400 视图库', '公安视频图像信息应用系统（GAT 1400）视图库接口 mock：注册（POST /VIID/System/Register）颁发 User-Token 并存 cache；对象上报（POST /VIID/Object/ObjectList）用 store 持久化，查询（GET /VIID/Object/ObjectList）从 store 按 owner 过滤。业务实体（上报对象）用 store，会话 token 用 cache。', 'HTTP', 'Video Surveillance', '2.0', '0.0.0.0', 9200, '[{"metric":"count","source":{"prefix":"token:","type":"cache"},"title":"已注册设备","type":"stat","unit":"个"},{"metric":"count","source":{"collection":"objects","type":"store"},"title":"上报对象","type":"stat","unit":"条"},{"metric":"count","source":{"prefix":"sub:","type":"cache"},"title":"订阅规则","type":"stat","unit":"条"},{"columns":[{"from":"key","label":"Token"},{"from":"value.registeredAt","label":"注册时间","type":"datetime"},{"from":"ttlSeconds","label":"剩余 TTL","type":"duration"}],"source":{"prefix":"token:","type":"cache"},"title":"已注册设备","type":"table"},{"columns":[{"from":"id","label":"ID"},{"from":"owner","label":"上报方"},{"from":"ObjectId","label":"对象 ID"},{"from":"ObjectType","label":"类型"},{"from":"ingestedAt","label":"入库时间","type":"datetime"}],"source":{"collection":"objects","type":"store"},"title":"对象库","type":"table"}]'),
    ('GBA BSF Bootstrapping', '3GPP GBA Bootstrapping Server Function (BSF) mock。NAF 发送 BIR (Bootstrapping Info Request) SOAP 请求，按 btid 返回 BIA (Bootstrapping Info Answer)，包含 meKeyMaterial (Ks_NAF)、impi、impu、ussList。支持 GBA_ME / GBA_U 两种模式。展示 HTTP SOAP/XML 场景匹配与模板插值。', 'HTTP', 'Telecom', '1.0', '0.0.0.0', 8082, null),
    ('OAuth2 OIDC Provider', 'OAuth2/OIDC 身份提供方 mock：client credentials 签发 access token，支持 token 校验、userinfo、scope 拒绝和无效客户端场景。', 'HTTP', 'Identity', '1.0', '0.0.0.0', 8088, null),
    ('SMS 短信平台', '外部短信服务 mock：发送短信后生成 messageId 并保存状态；支持查询发送结果、签名/模板错误、限流和余额不足。', 'HTTP', 'Communication', '1.0', '0.0.0.0', 8086, null),
    ('SNMP 网络设备', '网络交换机/路由器 SNMP v2c mock：系统描述、名称、接口状态和流量 OID，适合 GET、GETNEXT、GETBULK 轮询验证。', 'SNMP', 'Network', '1.0', '0.0.0.0', 16161, null)
  ) as v(name, description, protocol, category, version, host, port, panels_json)
 where not exists (select 1 from templates t where t.name = v.name and t.scope = 'SYSTEM');

-- 2) Endpoints of the seeded templates (only when the template has no endpoint rows yet).
insert into template_endpoints (template_id, name, sort_order, route, request_schema, response_schema,
                                response_mode, script_language, script_content, created_at, updated_at)
select t.id, v.name, v.sort_order, v.route, v.request_schema, v.response_schema,
       v.response_mode, v.script_language, v.script_content, localtimestamp, localtimestamp
  from (values
    ('3A 认证授权计费', 'Authenticate', 0, '{"method":"POST","path":"/aaa/authenticate"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {}; if (!body.username || !body.password) { response = { status_code: 400, body: { result: ''INVALID_REQUEST'' } }; } else if (body.password !== ''mockx-pass'') { response = { status_code: 401, body: { result: ''ACCESS_REJECT'', reason: ''invalid credentials'' } }; } else { var sid = ''aaa-'' + Math.random().toString(36).slice(2); cache.put(''aaa:'' + sid, { username: body.username, startedAt: Date.now() }, 3600); response = { status_code: 200, body: { result: ''ACCESS_ACCEPT'', sessionId: sid, expiresIn: 3600 } }; }'),
    ('3A 认证授权计费', 'Authorize', 1, '{"method":"POST","path":"/aaa/authorize"}', null, null, 'SCRIPT', 'javascript', 'var sid = (request.body || {}).sessionId || ''''; var session = cache.get(''aaa:'' + sid); if (!session) { response = { status_code: 403, body: { result: ''ACCESS_REJECT'', reason: ''unknown session'' } }; } else { response = { status_code: 200, body: { result: ''ACCESS_ACCEPT'', policy: { bandwidthKbps: 10240, quotaMb: 1024 } } }; }'),
    ('3A 认证授权计费', 'Accounting', 2, '{"method":"POST","path":"/aaa/accounting"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {}; var sid = body.sessionId || ''''; var session = cache.get(''aaa:'' + sid); if (!session) { response = { status_code: 404, body: { result: ''UNKNOWN_SESSION'' } }; } else { store.insert(''accounting'', { sessionId: sid, username: session.username, type: body.type || ''INTERIM'', bytes: body.bytes || 0, createdAt: Date.now() }); if (body.type === ''STOP'') cache.remove(''aaa:'' + sid); response = { status_code: 200, body: { result: ''ACCOUNTING_ACCEPT'' } }; }'),
    ('CoAP 传感器', 'Read temperature', 0, '{"method":"GET","path":"/sensors/temperature"}', null, null, 'SCRIPT', 'javascript', 'var config = cache.get(''sensor-config'') || { interval: 30 }; response = { status_code: 205, body: { value: 22.5, unit: ''C'', interval: config.interval, timestamp: Date.now() } };'),
    ('CoAP 传感器', 'Update sampling config', 1, '{"method":"PUT","path":"/sensors/config"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {}; if (!body.interval || Number(body.interval) < 1) { response = { status_code: 400, body: { code: ''INVALID_INTERVAL'' } }; } else { cache.put(''sensor-config'', { interval: Number(body.interval) }, 86400); response = { status_code: 204, body: { updated: true } }; }'),
    ('CoAP 传感器', 'Control actuator', 2, '{"method":"POST","path":"/actuators/relay"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {}; if (body.state !== ''on'' && body.state !== ''off'') { response = { status_code: 400, body: { code: ''INVALID_STATE'' } }; } else { cache.put(''relay-state'', body.state, 86400); response = { status_code: 204, body: { state: body.state } }; }'),
    ('Diameter EAP AAA 认证', 'EAP Authentication (DER/DEA)', 0, '{"application_id":16777264,"command_code":268}', null, null, 'SCRIPT', 'javascript', 'var avps = request.avps || {};
var userName = String(avps[''User-Name''] || '''');
var sessionId = String(request.session_id || avps[''Session-Id''] || '''');
var stationId = String(avps[''Calling-Station-Id''] || '''');
if (!userName || !sessionId) {
  response = { ''Result-Code'': 5005, ''avps'': { ''Error-Message'': ''User-Name and Session-Id are required'' } };
} else if (userName.indexOf(''reject.'') === 0) {
  store.insert(''eap_auth_history'', { sessionId: sessionId, userName: userName, event: ''DER'', result: ''REJECT'', createdAt: Date.now() });
  response = { ''Result-Code'': 4001, ''avps'': { ''User-Name'': userName, ''Error-Message'': ''Authentication rejected by MockX policy'' } };
} else {
  cache.put(''eap:'' + sessionId, { userName: userName, stationId: stationId, originHost: request.origin_host || '''', createdAt: Date.now() }, 3600);
  store.insert(''eap_auth_history'', { sessionId: sessionId, userName: userName, event: ''DER'', result: ''ACCEPT'', createdAt: Date.now() });
  response = { ''Result-Code'': 2001, ''avps'': { ''User-Name'': userName } };
}'),
    ('Diameter EAP AAA 认证', 'Session Termination (STR/STA)', 1, '{"application_id":16777264,"command_code":275}', null, null, 'SCRIPT', 'javascript', 'var avps = request.avps || {};
var userName = String(avps[''User-Name''] || '''');
var sessionId = String(request.session_id || avps[''Session-Id''] || '''');
var session = sessionId ? cache.get(''eap:'' + sessionId) : null;
if (sessionId) cache.remove(''eap:'' + sessionId);
store.insert(''eap_auth_history'', { sessionId: sessionId, userName: userName || (session && session.userName) || '''', event: ''STR'', result: session ? ''TERMINATED'' : ''ALREADY_TERMINATED'', createdAt: Date.now() });
response = { ''Result-Code'': 2001, ''avps'': userName ? { ''User-Name'': userName } : {} };'),
    ('Diameter Gy 在线计费', 'Credit-Control-Request', 0, '{"application_id":4,"command_code":272}', null, null, 'SCRIPT', 'javascript', 'var avps = request.avps || {}; var sid = avps[''Session-Id''] || request.session_id || ''unknown''; var user = avps[''User-Name''] || ''unknown''; var type = Number(avps[''CC-Request-Type''] || 1); if (user === ''insufficient@example.com'') { response = { ''Result-Code'': 4012, avps: { ''Session-Id'': sid, ''Error-Message'': ''credit limit reached'' } }; } else if (type === 1) { cache.put(''gy:'' + sid, { user: user, granted: 104857600, used: 0 }, 3600); response = { ''Result-Code'': 2001, avps: { ''Session-Id'': sid, ''Granted-Service-Unit'': { ''CC-Total-Octets'': 104857600 } } }; } else if (type === 2) { var session = cache.get(''gy:'' + sid); if (!session) { response = { ''Result-Code'': 5002, avps: { ''Session-Id'': sid, ''Error-Message'': ''unknown session'' } }; } else { session.used = session.used + Number(avps[''Used-Service-Unit''] || 0); cache.put(''gy:'' + sid, session, 3600); response = { ''Result-Code'': 2001, avps: { ''Session-Id'': sid, ''Granted-Service-Unit'': { ''CC-Total-Octets'': 52428800 } } }; } } else { cache.remove(''gy:'' + sid); store.insert(''gy_history'', { sessionId: sid, user: user, result: ''TERMINATED'', createdAt: Date.now() }); response = { ''Result-Code'': 2001, avps: { ''Session-Id'': sid } }; }'),
    ('DRA 双信令认证', 'Authentication-Info-Request (AIR/ALA)', 0, '{"application_id":16777251,"command_code":318}', null, null, 'SCRIPT', 'javascript', 'var avps = request.avps || {};
var imsi = avps[''User-Name''] || ''unknown'';
var sid = request.session_id || imsi;
var rand = String(Math.random()*1e16 + 1e15).slice(0,16);
var autn = String(Math.random()*1e16 + 1e15).slice(0,16);
var xres = String(Math.random()*1e16 + 1e15).slice(0,16);
cache.put(''auth:'' + sid, { imsi: imsi, rand: rand, autn: autn, xres: xres }, 600);
response = {
  ''Result-Code'': 2001,
  ''avps'': {
    ''User-Name'': imsi,
    ''Session-Id'': sid,
    ''Subscription-Id-Data'': imsi
  }
};'),
    ('DRA 双信令认证', 'Update-Location-Request (ULR/ULA)', 1, '{"application_id":16777251,"command_code":316}', null, null, 'SCRIPT', 'javascript', 'var avps = request.avps || {};
var imsi = avps[''User-Name''] || ''unknown'';
var sid = request.session_id || imsi;
var v = cache.get(''auth:'' + sid);
if (!v) {
  store.insert(''auth_history'', { imsi: imsi, result: ''FAILED'', reason: ''no auth context'', createdAt: Date.now() });
  response = {
    ''Result-Code'': 4181,
    ''avps'': { ''Error-Message'': ''no authentication context for '' + imsi }
  };
} else if (v.imsi !== imsi) {
  store.insert(''auth_history'', { imsi: imsi, result: ''FAILED'', reason: ''IMSI mismatch'', createdAt: Date.now() });
  response = {
    ''Result-Code'': 4181,
    ''avps'': { ''Error-Message'': ''IMSI mismatch'' }
  };
} else {
  cache.remove(''auth:'' + sid);
  store.insert(''auth_history'', { imsi: imsi, result: ''SUCCESS'', createdAt: Date.now() });
  response = {
    ''Result-Code'': 2001,
    ''avps'': {
      ''User-Name'': imsi,
      ''Session-Id'': sid,
      ''Subscription-Id-Data'': imsi
    }
  };
}'),
    ('Echo API', 'Echo query', 0, '{"method":"GET","path":"/echo"}', null, null, 'SCRIPT', 'javascript', 'response = { status_code: 200, headers: { ''Content-Type'': ''application/json'' }, body: { method: ''GET'', query: request.query_params || {} } };'),
    ('Echo API', 'Echo body', 1, '{"method":"POST","path":"/echo"}', null, null, 'SCRIPT', 'javascript', 'response = { status_code: 200, headers: { ''Content-Type'': ''application/json'' }, body: { method: ''POST'', body: request.body || {} } };'),
    ('GAT1400 视图库', 'Register', 0, '{"method":"POST","path":"/VIID/System/Register"}', null, null, 'SCRIPT', 'javascript', 'var token = ''ut-'' + Math.random().toString(36).slice(2);
cache.put(''token:'' + token, { registeredAt: Date.now() }, 7200);
response = {
  status_code: 200,
  headers: { ''User-Token'': token, ''Content-Type'': ''application/json; charset=UTF-8'' },
  body: { ''UserToken'': token, ''ErrorCode'': 0, ''ErrorMessage'': ''OK'' }
};'),
    ('GAT1400 视图库', 'Keepalive', 1, '{"method":"POST","path":"/VIID/System/Keepalive"}', null, null, 'SCRIPT', 'javascript', 'var token = (request.headers || {})[''user-token''] || '''';
if (!cache.get(''token:'' + token)) {
  response = { status_code: 401, body: { ErrorCode: ''0x10'', ErrorMessage: ''invalid token'' } };
} else {
  response = { status_code: 200, body: { ErrorCode: 0, ErrorMessage: ''OK'' } };
}'),
    ('GAT1400 视图库', 'Subscribe', 2, '{"method":"POST","path":"/VIID/System/Subscribe"}', null, null, 'SCRIPT', 'javascript', 'var token = (request.headers || {})[''user-token''] || '''';
if (!cache.get(''token:'' + token)) {
  response = { status_code: 401, body: { ErrorCode: ''0x10'', ErrorMessage: ''invalid token'' } };
} else {
  var subId = ''sub-'' + Math.random().toString(36).slice(2);
  cache.put(''sub:'' + subId, request.body || {}, 3600);
  response = { status_code: 200, body: { SubscribeID: subId, ErrorCode: 0, ErrorMessage: ''OK'' } };
}'),
    ('GAT1400 视图库', 'Upload object', 3, '{"method":"POST","path":"/VIID/Object/ObjectList"}', null, null, 'SCRIPT', 'javascript', 'var token = (request.headers || {})[''user-token''] || '''';
var session = cache.get(''token:'' + token);
if (!session) {
  response = { status_code: 401, body: { ErrorCode: ''0x10'', ErrorMessage: ''invalid token'' } };
} else {
  var list = (request.body && request.body.ObjectList) || [];
  for (var i = 0; i < list.length; i++) {
    var o = list[i];
    o.owner = token;
    o.ingestedAt = Date.now();
    store.insert(''objects'', o);
  }
  response = { status_code: 200, body: { ErrorCode: 0, ErrorMessage: ''OK'', Count: list.length } };
}'),
    ('GAT1400 视图库', 'Query objects', 4, '{"method":"GET","path":"/VIID/Object/ObjectList"}', null, null, 'SCRIPT', 'javascript', 'var token = (request.headers || {})[''user-token''] || '''';
var session = cache.get(''token:'' + token);
if (!session) {
  response = { status_code: 401, body: { ErrorCode: ''0x10'', ErrorMessage: ''invalid token'' } };
} else {
  var list = store.find(''objects'', { owner: token }, 0);
  response = { status_code: 200, body: { ObjectList: list, ErrorCode: 0, ErrorMessage: ''OK'' } };
}'),
    ('GBA BSF Bootstrapping', 'BIR Bootstrappping Info Request', 0, '{"method":"POST","path":"/gba-service"}', '{"headers":[{"name":"Content-Type","required":true,"type":"string"}]}', null, 'SCENE', null, null),
    ('OAuth2 OIDC Provider', 'Token', 0, '{"method":"POST","path":"/oauth2/token"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {}; if (body.clientId !== ''mockx-client'' || body.clientSecret !== ''mockx-secret'') { response = { status_code: 401, body: { error: ''invalid_client'' } }; } else if (body.scope === ''forbidden'') { response = { status_code: 400, body: { error: ''invalid_scope'' } }; } else { var token = ''atk-'' + Math.random().toString(36).slice(2); var scope = body.scope || ''profile''; cache.put(''oauth:'' + token, { sub: body.subject || ''mockx-user'', scope: scope }, 3600); response = { status_code: 200, body: { access_token: token, token_type: ''Bearer'', expires_in: 3600, scope: scope } }; }'),
    ('OAuth2 OIDC Provider', 'UserInfo', 1, '{"method":"GET","path":"/oidc/userinfo"}', null, null, 'SCRIPT', 'javascript', 'var auth = (request.headers || {}).authorization || ''''; var token = auth.replace(/^Bearer\s+/i, ''''); var session = cache.get(''oauth:'' + token); if (!session) { response = { status_code: 401, body: { error: ''invalid_token'' } }; } else { response = { status_code: 200, body: { sub: session.sub, name: ''MockX User'', scope: session.scope } }; }'),
    ('SMS 短信平台', 'Send SMS', 0, '{"method":"POST","path":"/v1/messages"}', null, null, 'SCRIPT', 'javascript', 'var body = request.body || {};
var mobile = body.mobile || '''';
if (!/^1[3-9]\d{9}$/.test(mobile)) { response = { status_code: 400, body: { code: ''INVALID_MOBILE'', message: ''invalid mobile number'' } }; }
else if (body.signature === ''invalid'') { response = { status_code: 403, body: { code: ''SIGNATURE_ERROR'', message: ''signature rejected'' } }; }
else if (body.templateId === ''missing'') { response = { status_code: 400, body: { code: ''TEMPLATE_NOT_FOUND'', message: ''template not found'' } }; }
else if (body.mobile === ''13900000000'') { response = { status_code: 429, body: { code: ''RATE_LIMITED'', message: ''too many requests'' } }; }
else if (body.mobile === ''13800000000'') { response = { status_code: 402, body: { code: ''INSUFFICIENT_BALANCE'', message: ''insufficient balance'' } }; }
else { var id = ''sms-'' + Math.random().toString(36).slice(2); var item = { id: id, mobile: mobile, templateId: body.templateId || ''default'', status: ''ACCEPTED'', createdAt: Date.now() }; store.insert(''messages'', item); cache.put(''sms:'' + id, item, 86400); response = { status_code: 202, body: { code: ''OK'', messageId: id, status: ''ACCEPTED'' } }; }'),
    ('SMS 短信平台', 'Query SMS status', 1, '{"method":"GET","path":"/v1/messages/{messageId}"}', null, null, 'SCRIPT', 'javascript', 'var id = (request.path_variables || {}).messageId || ''''; var item = cache.get(''sms:'' + id); if (!item) { response = { status_code: 404, body: { code: ''NOT_FOUND'', message: ''message not found'' } }; } else { response = { status_code: 200, body: { messageId: item.id, mobile: item.mobile, status: item.status, deliveredAt: item.createdAt + 1000 } }; }'),
    ('SNMP 网络设备', 'sysDescr', 0, '{"oid":"1.3.6.1.2.1.1.1.0","pdu_type":"GET"}', null, null, 'SCENE', null, null),
    ('SNMP 网络设备', 'sysName', 1, '{"oid":"1.3.6.1.2.1.1.5.0","pdu_type":"GET"}', null, null, 'SCENE', null, null),
    ('SNMP 网络设备', 'ifOperStatus', 2, '{"oid":"1.3.6.1.2.1.2.2.1.8.1","pdu_type":"GET"}', null, null, 'SCENE', null, null),
    ('SNMP 网络设备', 'ifInOctets', 3, '{"oid":"1.3.6.1.2.1.2.2.1.10.1","pdu_type":"GET"}', null, null, 'SCENE', null, null)
  ) as v(template_name, name, sort_order, route, request_schema, response_schema,
         response_mode, script_language, script_content)
  join templates t on t.name = v.template_name and t.scope = 'SYSTEM'
 where not exists (select 1 from template_endpoints e where e.template_id = t.id);

-- 3) Scenes of the seeded endpoints.
insert into template_scenes (template_endpoint_id, name, sort_order, priority, match_condition, response_payload,
                             created_at, updated_at)
select e.id, v.name, v.sort_order, v.priority, v.match_condition, v.response_payload, localtimestamp, localtimestamp
  from (values
    ('GBA BSF Bootstrapping', 'BIR Bootstrappping Info Request', 'GBA_ME success', 0, 10, '{"body":{"requestBootstrappingInfoRequest":{"gbaUAware":"false"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>123456789012345@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <keyExpiryTime>2025-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2025-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_ME</gbaType>\n      <ussList>\n        <uss>\n          <id>1</id>\n          <type>0</type>\n          <nafGroup>default</nafGroup>\n          <uids>\n            <uid>imsi-460000000000000</uid>\n          </uids>\n          <flags>\n            <flag>0</flag>\n          </flags>\n        </uss>\n      </ussList>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('GBA BSF Bootstrapping', 'BIR Bootstrappping Info Request', 'GBA_U success (with uiccKeyMaterial)', 1, 10, '{"body":{"requestBootstrappingInfoRequest":{"gbaUAware":"true"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>123456789012345@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <uiccKeyMaterial>asdMZXRleWFtcGxlMTIzNDU2Nzg5MGFiY2RlZmdoaQ==</uiccKeyMaterial>\n      <keyExpiryTime>2025-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2025-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_U</gbaType>\n      <ussList>\n        <uss>\n          <id>1</id>\n          <type>0</type>\n          <nafGroup>default</nafGroup>\n          <uids>\n            <uid>imsi-460000000000000</uid>\n          </uids>\n          <flags>\n            <flag>0</flag>\n          </flags>\n        </uss>\n      </ussList>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('GBA BSF Bootstrapping', 'BIR Bootstrappping Info Request', 'BSF unavailable (SOAP fault)', 2, 5, '{"body":{"requestBootstrappingInfoRequest":{"btid":"btid-error"}}}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <soap:Fault>\n      <faultcode>soap:Server</faultcode>\n      <faultstring>Bootstrapping info not found for btid=btid-error</faultstring>\n    </soap:Fault>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":500}'),
    ('GBA BSF Bootstrapping', 'BIR Bootstrappping Info Request', 'default BIA response', 3, 0, '{}', '{"body":"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n  <soap:Body>\n    <typens:requestBootstrappingInfoResponse xmlns:typens=\"urn:3gpp:gba:GBAService:2010-02\">\n      <impu>tel:+8613800138000</impu>\n      <impi>default@naf.mnc000.mcc460.pub.3gppnetwork.org</impi>\n      <meKeyMaterial>YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=</meKeyMaterial>\n      <keyExpiryTime>2025-12-31T23:59:59Z</keyExpiryTime>\n      <bootstrappingInfoCreationTime>2025-01-01T00:00:00Z</bootstrappingInfoCreationTime>\n      <gbaType>GBA_ME</gbaType>\n      <ussList/>\n    </typens:requestBootstrappingInfoResponse>\n  </soap:Body>\n</soap:Envelope>","headers":{"Content-Type":"application/soap+xml;charset=utf-8"},"status_code":200}'),
    ('SNMP 网络设备', 'sysDescr', 'default', 0, 0, '{}', '{"error_status":"noError","type":"string","value":"MockX Network Device"}'),
    ('SNMP 网络设备', 'sysName', 'default', 0, 0, '{}', '{"error_status":"noError","type":"string","value":"mockx-edge-01"}'),
    ('SNMP 网络设备', 'ifOperStatus', 'default', 0, 0, '{}', '{"error_status":"noError","type":"integer","value":1}'),
    ('SNMP 网络设备', 'ifInOctets', 'default', 0, 0, '{}', '{"error_status":"noError","type":"counter32","value":429496}')
  ) as v(template_name, endpoint_name, name, sort_order, priority, match_condition, response_payload)
  join templates t on t.name = v.template_name and t.scope = 'SYSTEM'
  join template_endpoints e on e.template_id = t.id and e.name = v.endpoint_name
 where not exists (select 1 from template_scenes s where s.template_endpoint_id = e.id);
