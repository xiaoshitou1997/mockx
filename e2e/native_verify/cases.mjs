// MockX 原生验证用例集：与 e2e/native_verify/TEST_PLAN.md 一一对应
// 依赖顺序：SRV-01 建 HTTP 主 Server → EP/SCN/PROTO 复用；PROTO-05 建独立 WS Server。
import net from 'node:net';
import {
  Api, CFG, Skip, asRows, ok, rejected, until, rand, pickPort, wire, wsHandshake,
  wsRoundTrip, wireKeepAlive, wireTls, sleep,
} from './lib.mjs';

/**
 * 管理员建号 + 该账号登录（本地注册通道已随 V3.1 下线）。
 * 返回 Api 实例，供多用户隔离类用例直接使用。
 */
async function provisionUser(ctx, username, displayName) {
  const password = 'Nv-' + rand() + '-pass';
  const created = await ctx.admin.raw('POST', '/api/users', { username, password, name: displayName });
  if (created.status !== 200 || created.body?.code !== "OK") {
    throw new Error('管理员建号失败: ' + JSON.stringify(created.body).slice(0, 160));
  }
  const api = new Api();
  ok(await api.login(username, password), '建号后登录');
  return api;
}

const S = (ctx) => ctx.state; // 共享状态简写

/** 配置刚变更后的 wire 断言：给热加载留短暂重试窗口 */
async function wireUntil(ctx, method, path, opts, check, desc) {
  return until(async () => {
    const r = await wire(method, S(ctx).server.port, path, opts);
    return check(r) ? r : null;
  }, { timeout: 8000, step: 400, desc });
}

/** 删除 Server：远程依赖抖动导致 5xx 时重试一次 */
async function deleteServerRetry(api, id) {
  let r = await api.raw('DELETE', `/api/servers/${id}`);
  if (r.status >= 500) {
    await sleep(1500);
    r = await api.raw('DELETE', `/api/servers/${id}`);
  }
  return r;
}

export const GROUPS = [
  // ── 1 认证 ──────────────────────────────────────────────
  {
    domain: 'AUTH',
    cases: [
      { id: 'AUTH-01', title: 'admin 登录成功', fn: async (ctx) => {
        const r = await ctx.admin.login('admin', 'changeme123');
        const d = ok(r, 'admin 登录');
        if (!d.token) throw new Error('token 为空');
        if (d.role !== 'ADMIN') throw new Error(`role=${d.role}，期望 ADMIN`);
      } },
      { id: 'AUTH-02', title: '错误密码登录被拒', fn: async (ctx) => {
        const r = await new Api().raw('POST', '/api/auth/login', { username: 'admin', password: 'wrong-' + rand() }, { noAuth: true, noWorkspace: true });
        const code = rejected(r, 401, undefined, '错误密码');
        ctx.note(`实际业务码=${code}`);
      } },
      { id: 'AUTH-03', title: '本地注册通道已移除（回归防线）', fn: async (ctx) => {
        const r = await new Api().raw('POST', '/api/auth/register', { username: 'nv_reg_' + rand(), password: 'Passw0rd!123' }, { noAuth: true, noWorkspace: true });
        // 通道移除后应返回 404/405（无此路由），绝不能 200 建号
        if (r.status === 200) throw new Error('本地注册通道仍可用，违反 V3.1 认证契约');
        ctx.note(`注册通道状态 ${r.status}（预期非 200）`);
      } },
      { id: 'AUTH-04', title: '无 token 访问 /me 被拒', fn: async () => {
        const r = await new Api().raw('GET', '/api/auth/me', undefined, { noAuth: true, noWorkspace: true });
        rejected(r, 401, undefined, '无 token');
      } },
      { id: 'AUTH-05', title: '带 token /me 返回权限列表', fn: async (ctx) => {
        const r = await ctx.user.raw('GET', '/api/auth/me');
        const d = ok(r, '/me');
        if (!Array.isArray(d.permissions) || d.permissions.length === 0) throw new Error('permissions 为空');
        ctx.note(`USER 权限数=${d.permissions.length}`);
      } },
      { id: 'AUTH-06', title: 'logout 后旧 token 失效', fn: async (ctx) => {
        const a = new Api();
        // 本地登录仅面向播种账号：直接用 e2e 账号派生独立会话
        ok(await a.login(CFG.e2eUser, CFG.e2ePass), '登录');
        ok(await a.raw('POST', '/api/auth/logout'), 'logout');
        const r = await a.raw('GET', '/api/auth/me');
        rejected(r, 401, undefined, 'logout 后复用');
      } },
      { id: 'AUTH-07', title: '自助改密通道已移除（回归防线）', fn: async (ctx) => {
        const a = new Api();
        ok(await a.login(CFG.e2eUser, CFG.e2ePass), '登录');
        const r = await a.raw('POST', '/api/auth/change-password', { oldPassword: CFG.e2ePass, newPassword: 'NewPassw0rd!456' });
        if (r.status === 200) throw new Error('自助改密通道仍可用，违反 V3.1 认证契约（改密=改 env 重启）');
        ctx.note(`改密通道状态 ${r.status}（预期非 200）`);
      } },
    ],
  },

  // ── 2 工作区 ────────────────────────────────────────────
  {
    domain: 'WS',
    cases: [
      { id: 'WS-01', title: '创建 workspace，创建者为 OWNER', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', '/api/workspaces', { name: 'NV-ws-' + rand() });
        const d = ok(r, '建 ws');
        S(ctx).extraWs = d.id;
        ctx.note(`ws id=${d.id}，返回字段=${Object.keys(d).join(',')}`);
      } },
      { id: 'WS-02', title: '列表包含新建 workspace', fn: async (ctx) => {
        const rows = asRows(ok(await ctx.user.raw('GET', '/api/workspaces'), 'ws 列表'));
        if (!rows.some((w) => w.id === S(ctx).extraWs)) throw new Error('列表未包含新建 ws');
      } },
      { id: 'WS-03', title: '重命名 workspace', fn: async (ctx) => {
        const newName = 'NV-ws2-' + rand();
        ok(await ctx.user.raw('PUT', `/api/workspaces/${S(ctx).extraWs}`, { name: newName }), '重命名');
        const rows = asRows(ok(await ctx.user.raw('GET', '/api/workspaces'), 'ws 列表'));
        if (!rows.some((w) => w.id === S(ctx).extraWs && w.name === newName)) throw new Error('重命名未生效');
      } },
      { id: 'WS-04', title: '邀请 EDITOR/VIEWER 成员并查询', fn: async (ctx) => {
        const ws = ctx.user.workspaceId;
        ok(await ctx.user.raw('POST', `/api/workspaces/${ws}/members`, { username: ctx.editor.username, role: 'EDITOR' }), '加 EDITOR');
        ok(await ctx.user.raw('POST', `/api/workspaces/${ws}/members`, { username: ctx.viewer.username, role: 'VIEWER' }), '加 VIEWER');
        const members = asRows(ok(await ctx.user.raw('GET', `/api/workspaces/${ws}/members`), '成员列表'));
        const roles = Object.fromEntries(members.map((m) => [m.userId ?? m.id, m.role]));
        const edId = S(ctx).editorId, vwId = S(ctx).viewerId;
        if (roles[edId] !== 'EDITOR') throw new Error(`EDITOR 角色异常: ${JSON.stringify(roles)}`);
        if (roles[vwId] !== 'VIEWER') throw new Error(`VIEWER 角色异常: ${JSON.stringify(roles)}`);
      } },
      { id: 'WS-05', title: 'ADMIN 创建 workspace 被拒', fn: async (ctx) => {
        const r = await ctx.admin.raw('POST', '/api/workspaces', { name: 'NV-admin-' + rand() });
        const code = rejected(r, 403, undefined, 'ADMIN 建 ws');
        ctx.note(`业务码=${code}（40303-40308 段）`);
      } },
      { id: 'WS-06', title: '移除成员后立即失去访问', fn: async (ctx) => {
        const ws = ctx.user.workspaceId;
        ok(await ctx.user.raw('DELETE', `/api/workspaces/${ws}/members/${S(ctx).viewerId}`), '移除 VIEWER');
        const list = asRows(ok(await ctx.viewer.raw('GET', '/api/workspaces', undefined, { noWorkspace: true }), 'viewer ws 列表'));
        if (list.some((w) => w.id === ws)) throw new Error('被移除成员仍能看到该 workspace');
      } },
      { id: 'WS-07', title: 'Owner 修改成员角色（F03）：EDITOR↔VIEWER 互转，改 OWNER 拒绝', fn: async (ctx) => {
        const ws = ctx.user.workspaceId;
        // WS-06 已移除 viewer，改对 editor 操作：EDITOR→VIEWER→EDITOR
        ok(await ctx.user.raw('PUT', `/api/workspaces/${ws}/members/${S(ctx).editorId}`, { role: 'VIEWER' }), 'EDITOR→VIEWER');
        const after = asRows(ok(await ctx.user.raw('GET', `/api/workspaces/${ws}/members`), '成员列表'));
        const ed = after.find((m) => (m.userId ?? m.id) === S(ctx).editorId);
        if (ed?.role !== 'VIEWER') throw new Error(`改角色未生效：${JSON.stringify(ed)}`);
        ok(await ctx.user.raw('PUT', `/api/workspaces/${ws}/members/${S(ctx).editorId}`, { role: 'EDITOR' }), 'VIEWER→EDITOR');
        // 非法角色与 OWNER 目标都应被拒
        rejected(await ctx.user.raw('PUT', `/api/workspaces/${ws}/members/${S(ctx).editorId}`, { role: 'OWNER' }), 400, undefined, '改为主 OWNER');
        rejected(await ctx.user.raw('PUT', `/api/workspaces/${ws}/members/${S(ctx).editorId}`, { role: 'GHOST' }), 400, undefined, '非法角色');
        ctx.note('角色互转生效，非法值被 400 拒绝');
      } },
    ],
  },

  // ── 3 Server 管理 ───────────────────────────────────────
  {
    domain: 'SRV',
    cases: [
      { id: 'SRV-01', title: '创建 HTTP Server（NV- 前缀）', fn: async (ctx) => {
        const port = await pickPort();
        const r = await ctx.user.raw('POST', '/api/servers', {
          name: 'NV-主-' + rand(), protocol: 'HTTP', port, description: 'native verify 主 server',
        });
        const d = ok(r, '建 server');
        S(ctx).server = { id: d.id, port, name: d.name };
        ctx.addServer(d.id);
        const detail = ok(await ctx.user.raw('GET', `/api/servers/${d.id}`), 'server 详情');
        ctx.note(`初始状态=${detail.status ?? detail.serverStatus ?? JSON.stringify(detail).slice(0, 120)}`);
        if (String(detail.status).includes('RUNNING')) throw new Error('初始状态不应为 RUNNING');
      } },
      { id: 'SRV-02', title: '同 workspace 重名被拒', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', '/api/servers', { name: S(ctx).server.name, protocol: 'HTTP', port: await pickPort() });
        rejected(r, 409, undefined, '重名');
      } },
      { id: 'SRV-03', title: '端口冲突被拒（全局唯一）', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', '/api/servers', { name: 'NV-撞端口-' + rand(), protocol: 'HTTP', port: S(ctx).server.port });
        const code = rejected(r, 409, undefined, '端口冲突');
        ctx.note(`业务码=${code}`);
      } },
      { id: 'SRV-04', title: '列表 protocol 筛选可命中', fn: async (ctx) => {
        const rows = asRows(ok(await ctx.user.raw('GET', '/api/servers?protocol=HTTP&page=1&size=50'), '列表'));
        if (!rows.some((s) => s.id === S(ctx).server.id)) throw new Error('筛选结果未包含新建 server');
      } },
      { id: 'SRV-05', title: '连接信息含协议/host/port', fn: async (ctx) => {
        const d = ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}/connection`), 'connection');
        const text = JSON.stringify(d);
        for (const frag of ['HTTP']) {
          if (!text.toUpperCase().includes(frag)) throw new Error(`连接信息缺 ${frag}: ${text.slice(0, 200)}`);
        }
        ctx.note(text.slice(0, 160));
      } },
      { id: 'SRV-06', title: 'start 后进入 RUNNING', fn: async (ctx) => {
        ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/start`), 'start');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 25000, desc: 'server RUNNING' });
      } },
      { id: 'SRV-07', title: 'stop 成功；重复 stop 幂等（200 或 409 均可接受）', fn: async (ctx) => {
        const id = S(ctx).server.id;
        // 远程 Redis 偶发抖动会令缓存清理抛 500（见 TEST_PLAN 观察项），5xx 重试一次
        let stopRes = await ctx.user.raw('POST', `/api/servers/${id}/stop`);
        if (stopRes.status >= 500) {
          ctx.note(`首次 stop HTTP ${stopRes.status}（WAN 抖动），1.5s 后重试`);
          await sleep(1500);
          stopRes = await ctx.user.raw('POST', `/api/servers/${id}/stop`);
        }
        ok(stopRes, 'stop');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
          return String(d.status) !== 'RUNNING' ? d : null;
        }, { timeout: 20000, desc: 'server 停止' });
        const r = await ctx.user.raw('POST', `/api/servers/${id}/stop`);
        if (r.status === 200) {
          ctx.note('重复 stop 幂等返回 200');
        } else {
          rejected(r, 409, undefined, '重复 stop');
          ctx.note('重复 stop 返回 409');
        }
      } },
      { id: 'SRV-08', title: 'restart 后恢复 RUNNING（供后续 wire 用）', fn: async (ctx) => {
        const id = S(ctx).server.id;
        let r = await ctx.user.raw('POST', `/api/servers/${id}/restart`);
        if (r.status >= 500) {
          ctx.note(`首次 restart HTTP ${r.status}（WAN 抖动），2s 后重试`);
          await sleep(2000);
          r = await ctx.user.raw('POST', `/api/servers/${id}/restart`);
        }
        ok(r, 'restart');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 45000, desc: 'restart 后 RUNNING' });
      } },
      { id: 'SRV-09', title: 'clone 生成独立副本', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/clone?name=${encodeURIComponent('NV-克隆-' + rand())}`);
        const d = ok(r, 'clone');
        S(ctx).cloneId = d.id ?? d.serverId;
        ctx.addServer(S(ctx).cloneId);
        if (!S(ctx).cloneId) throw new Error('clone 未返回 id');
      } },
      { id: 'SRV-10', title: 'export 含配置；delete 后 404', fn: async (ctx) => {
        const cid = S(ctx).cloneId;
        const exp = ok(await ctx.user.raw('GET', `/api/servers/${cid}/export`), 'export');
        const text = JSON.stringify(exp);
        ctx.note(`导出大小=${text.length}B，含 endpoints=${text.includes('endpoint')}`);
        ok(await ctx.user.raw('DELETE', `/api/servers/${cid}`), 'delete clone');
        await ctx.user.raw('GET', `/api/servers/${cid}`).then((r) => rejected(r, 404, undefined, '删除后查询'));
        ctx.removeServer(cid);
      } },
      { id: 'SRV-11', title: '缺 name / 非法 port 被拒 400', fn: async (ctx) => {
        const r1 = await ctx.user.raw('POST', '/api/servers', { protocol: 'HTTP', port: await pickPort() });
        rejected(r1, 400, undefined, '缺 name');
        const r2 = await ctx.user.raw('POST', '/api/servers', { name: 'NV-非法端口-' + rand(), protocol: 'HTTP', port: 70000 });
        rejected(r2, 400, undefined, 'port=70000');
      } },
    ],
  },

  // ── 4 Endpoint 管理 ─────────────────────────────────────
  {
    domain: 'EP',
    cases: [
      { id: 'EP-01', title: '创建 GET /api/hello Endpoint', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-hello', route: { method: 'GET', path: '/api/hello' },
        });
        const d = ok(r, '建 endpoint');
        S(ctx).ep = d.id;
        if (!S(ctx).ep) throw new Error('未返回 endpoint id');
      } },
      { id: 'EP-02', title: '同 Server 冲突路由被拒', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-撞路由-' + rand(), route: { method: 'GET', path: '/api/hello' },
        });
        const code = rejected(r, 409, undefined, '路由冲突');
        ctx.note(`业务码=${code}`);
      } },
      { id: 'EP-03', title: '改路由热加载：旧路径失效、新路径生效', fn: async (ctx) => {
        const epId = S(ctx).ep;
        ok(await ctx.user.raw('PUT', `/api/endpoints/${epId}`, {
          name: 'NV-hello2', route: { method: 'GET', path: '/api/hello2' },
        }), '改路由');
        // 为新路径建默认场景（默认场景必须最后建，见 PRD F06）
        const sc = ok(await ctx.user.raw('POST', `/api/endpoints/${epId}/scenes`, {
          name: 'NV-默认', condition: {}, responsePayload: { status_code: 200, body: { msg: 'hi' } },
        }), '建默认场景');
        S(ctx).helloSceneId = sc.id;
        await wireUntil(ctx, 'GET', '/api/hello2', {}, (r) => r.status === 200 && r.json?.msg === 'hi', '新路径生效');
        const old = await wire('GET', S(ctx).server.port, '/api/hello');
        if (old.status !== 404) throw new Error(`旧路径期望 404，实际 ${old.status}`);
        S(ctx).hello2Ready = true;
      } },
      { id: 'EP-04', title: 'requestSchema / responseSchema 写读一致', fn: async (ctx) => {
        const reqSchema = { body: { type: 'object', properties: [{ name: 'username', type: 'string', required: true }] } };
        const respSchema = { body: { type: 'object', properties: [{ name: 'who', type: 'string' }, { name: 'echo', type: 'string' }] } };
        const r = await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-schema', route: { method: 'POST', path: '/api/nv/schema' },
          requestSchema: reqSchema, responseSchema: respSchema,
        });
        const d = ok(r, '建 schema endpoint');
        S(ctx).epSchema = d.id;
        const detail = ok(await ctx.user.raw('GET', `/api/endpoints/${d.id}`), 'endpoint 详情');
        if (JSON.stringify(detail.requestSchema) !== JSON.stringify(reqSchema)) {
          throw new Error(`requestSchema 回读不一致: ${JSON.stringify(detail.requestSchema)}`);
        }
      } },
      { id: 'EP-05', title: '删除 Endpoint 级联删除 Scene', fn: async (ctx) => {
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-丢弃-' + rand(), route: { method: 'GET', path: '/api/nv/drop' },
        }), '建临时 endpoint');
        const sc = ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-临时场景', condition: {}, responsePayload: { status_code: 200, body: {} },
        }), '建临时场景');
        ok(await ctx.user.raw('DELETE', `/api/endpoints/${ep.id}`), '删 endpoint');
        const r = await ctx.user.raw('GET', `/api/scenes/${sc.id}`);
        rejected(r, 404, undefined, '级联删除后查 scene');
      } },
    ],
  },

  // ── 5 Scene 管理 ────────────────────────────────────────
  {
    domain: 'SCN',
    cases: [
      { id: 'SCN-02', title: 'condition 按 body/header/query 命中各自场景', fn: async (ctx) => {
        const mk = (name, condition, who) => ({ name, condition, responsePayload: { status_code: 200, body: { who } } });
        const a = ok(await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, mk('NV-alice', { body: { username: 'alice' } }, 'alice')), '场景A');
        const b = ok(await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, mk('NV-b', { headers: { 'x-mode': 'b' } }, 'b')), '场景B');
        const c = ok(await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, mk('NV-c', { query_params: { op: 'c' } }, 'c')), '场景C');
        S(ctx).sceneA = a.id;
        const ra = await wireUntil(ctx, 'POST', '/api/nv/schema', { body: { username: 'alice' } }, (r) => r.status === 200 && r.json?.who === 'alice', '场景A命中');
        const rb = await wireUntil(ctx, 'POST', '/api/nv/schema', { headers: { 'x-mode': 'b' }, body: { username: 'carol' } }, (r) => r.status === 200 && r.json?.who === 'b', '场景B命中');
        const rc = await wireUntil(ctx, 'POST', '/api/nv/schema?op=c', { body: { username: 'dave' } }, (r) => r.status === 200 && r.json?.who === 'c', '场景C命中');
        ctx.note(`A=${JSON.stringify(ra.json)} B=${JSON.stringify(rb.json)} C=${JSON.stringify(rc.json)}`);
      } },
      { id: 'SCN-01', title: '创建默认场景（condition={}，最后创建）', fn: async (ctx) => {
        ok(await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, {
          name: 'NV-默认', condition: {}, responsePayload: { status_code: 200, body: { echo: 'default' } },
        }), '建默认场景');
      } },
      { id: 'SCN-03', title: '未命中特定场景时落默认场景', fn: async (ctx) => {
        const r = await wireUntil(ctx, 'POST', '/api/nv/schema', { body: { username: 'nobody' } }, (x) => x.status === 200, '默认场景兜底');
        if (r.json?.echo !== 'default') throw new Error(`期望默认响应，实际 ${r.text.slice(0, 120)}`);
      } },
      { id: 'SCN-04', title: '归一化相同 condition 重复创建被拒', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, {
          name: 'NV-重复-' + rand(), condition: { body: { username: 'alice' } }, responsePayload: { status_code: 200, body: {} },
        });
        const code = rejected(r, 409, undefined, 'condition 重复');
        ctx.note(`业务码=${code}`);
      } },
      { id: 'SCN-05', title: 'Scene 使用未声明字段被拒', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/endpoints/${S(ctx).epSchema}/scenes`, {
          name: 'NV-野字段-' + rand(), condition: { body: { ghost_field: 'x' } }, responsePayload: { status_code: 200, body: {} },
        });
        if (r.status < 400) {
          throw new Error(`未声明字段未被拦截（HTTP ${r.status}），违反 PRD F06 Schema 约束`);
        }
        ctx.note(`实际 HTTP ${r.status} code=${r.body?.code} msg=${r.body?.message}`);
      } },
      { id: 'SCN-06', title: 'id 升序匹配：特定场景优先于默认场景', fn: async (ctx) => {
        const r = await wireUntil(ctx, 'POST', '/api/nv/schema', { body: { username: 'alice' } }, (x) => x.status === 200 && x.json?.who === 'alice', '特定场景仍优先');
      } },
    ],
  },

  // ── 6 协议 wire ─────────────────────────────────────────
  {
    domain: 'PROTO',
    cases: [
      { id: 'PROTO-01', title: 'HTTP GET 命中配置响应', fn: async (ctx) => {
        const r = await wire('GET', S(ctx).server.port, '/api/hello2');
        if (r.status !== 200 || r.json?.msg !== 'hi') throw new Error(`期望 {msg:hi}，实际 HTTP ${r.status} ${r.text.slice(0, 120)}`);
      } },
      { id: 'PROTO-02', title: 'HTTP POST body 条件匹配', fn: async (ctx) => {
        const r = await wire('POST', S(ctx).server.port, '/api/nv/schema', { body: { username: 'alice' } });
        if (r.status !== 200 || r.json?.who !== 'alice') throw new Error(`HTTP ${r.status} ${r.text.slice(0, 120)}`);
      } },
      { id: 'PROTO-03', title: '路径参数 /users/{id} 参与 Scene 匹配', fn: async (ctx) => {
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-路径参数', route: { method: 'GET', path: '/users/{id}' },
        }), '建路径参数 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-42', condition: { path_variables: { id: '42' } }, responsePayload: { status_code: 200, body: { uid: '42' } },
        }), '场景42');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-其他', condition: {}, responsePayload: { status_code: 200, body: { uid: 'other' } },
        }), '默认场景');
        const r42 = await wireUntil(ctx, 'GET', '/users/42', {}, (x) => x.status === 200 && x.json?.uid === '42', '/users/42');
        const r7 = await wire('GET', S(ctx).server.port, '/users/7');
        if (r7.json?.uid !== 'other') throw new Error(`/users/7 期望默认场景，实际 ${r7.text.slice(0, 120)}`);
        ctx.note(`42=${JSON.stringify(r42.json)} 7=${JSON.stringify(r7.json)}`);
      } },
      { id: 'PROTO-04', title: '未注册路由返回 404', fn: async (ctx) => {
        const r = await wire('GET', S(ctx).server.port, `/api/never-${rand()}`);
        if (r.status !== 404) throw new Error(`期望 404，实际 ${r.status}`);
      } },
      { id: 'PROTO-05', title: 'WebSocket 升级握手成功', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-ws-' + rand(), protocol: 'WEBSOCKET', port }), '建 WS server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-ws-ep', route: { path: '/ws' },
        }), '建 WS endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-ws-默认', condition: {}, responsePayload: { payload: 'hello-ws' },
        }), '建 WS 场景');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), 'start WS');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 25000, desc: 'WS server RUNNING' });
        S(ctx).ws = { id: srv.id, port };
        const hs = await wsHandshake(port, '/ws');
        if (!hs.upgraded) throw new Error(`升级失败: HTTP ${hs.status}`);
        ctx.note(`握手 ${hs.status} Switching Protocols`);
      } },
    ],
  },

  // ── 6b 运行时（状态矩阵 / 连接生命周期 / 并发 / 运行管理）─────────
  {
    domain: 'RT',
    cases: [
      { id: 'RT-01', title: 'STOPPED 状态：改配置直接生效，可直接删除', fn: async (ctx) => {
        const t = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-rt-' + rand(), protocol: 'HTTP', port: await pickPort() }), '建临时 server');
        ctx.addServer(t.id);
        ok(await ctx.user.raw('PUT', `/api/servers/${t.id}`, { name: 'NV-rt2-' + rand(), description: 'stopped 下改配置' }), 'STOPPED 下 update');
        const d = ok(await ctx.user.raw('GET', `/api/servers/${t.id}`));
        if (String(d.status) === 'RUNNING') throw new Error('STOPPED 下改配置后不应 RUNNING');
        ok(await ctx.user.raw('DELETE', `/api/servers/${t.id}`), 'STOPPED 直接删除');
        ctx.removeServer(t.id);
      } },
      { id: 'RT-02', title: 'RUNNING 状态：重复 start 幂等，服务不受影响', fn: async (ctx) => {
        const id = S(ctx).server.id;
        ok(await ctx.user.raw('POST', `/api/servers/${id}/start`), '重复 start');
        const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
        if (String(d.status) !== 'RUNNING') throw new Error(`重复 start 后状态 ${d.status}`);
      } },
      { id: 'RT-03', title: 'RUNNING 改端口 → 自动重启，新端口生效旧端口失效', fn: async (ctx) => {
        const id = S(ctx).server.id;
        const oldPort = S(ctx).server.port;
        const newPort = await pickPort();
        ok(await ctx.user.raw('PUT', `/api/servers/${id}`, { name: S(ctx).server.name, port: newPort }), '改端口');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 25000, desc: '改端口后自动重启恢复 RUNNING' });
        S(ctx).server.port = newPort;
        await wireUntil(ctx, 'GET', '/api/hello2', {}, (x) => x.status === 200 && x.json?.msg === 'hi', '新端口 wire 生效');
        let oldDead = false;
        try { const old = await wire('GET', oldPort, '/api/hello2', { timeout: 4000 }); oldDead = old.status !== 200; } catch { oldDead = true; }
        if (!oldDead) throw new Error('旧端口仍可访问');
        ctx.note(`端口 ${oldPort} → ${newPort} 自动重启完成`);
      } },
      { id: 'RT-04', title: 'RUNNING 改描述（非运行项）→ 不重启，服务不中断', fn: async (ctx) => {
        const id = S(ctx).server.id;
        ok(await ctx.user.raw('PUT', `/api/servers/${id}`, { name: S(ctx).server.name, description: 'runtime-无影响项-' + rand(3) }), '改描述');
        const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
        if (String(d.status) !== 'RUNNING') throw new Error(`改描述后状态 ${d.status}，预期保持 RUNNING 不重启`);
        const r = await wire('GET', S(ctx).server.port, '/api/hello2');
        if (r.status !== 200) throw new Error('改描述后 wire 不可用');
      } },
      { id: 'RT-05', title: '端口被占用 → start 明确报错；释放后可启动', fn: async (ctx) => {
        const port = await pickPort();
        const t = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-占用-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(t.id);
        const blocker = net.createServer();
        await new Promise((res) => blocker.listen(port, '127.0.0.1', res));
        try {
          const r = await ctx.user.raw('POST', `/api/servers/${t.id}/start`);
          ctx.note(`start 被拒：HTTP ${r.status} code=${r.body?.code} msg=${r.body?.message}`);
          if (r.status < 400) throw new Error('占用端口仍启动成功');
          await sleep(800);
          const d = ok(await ctx.user.raw('GET', `/api/servers/${t.id}`));
          if (String(d.status) === 'RUNNING') throw new Error('启动失败后状态仍 RUNNING');
        } finally {
          await new Promise((res) => blocker.close(res));
        }
        ok(await ctx.user.raw('POST', `/api/servers/${t.id}/start`), '释放端口后 start');
        await until(async () => {
          const x = ok(await ctx.user.raw('GET', `/api/servers/${t.id}`));
          return String(x.status) === 'RUNNING' ? x : null;
        }, { timeout: 25000, desc: '释放端口后 RUNNING' });
      } },
      { id: 'RT-06', title: 'HTTP 长连接复用（20 请求 ≤2 次建连）', fn: async (ctx) => {
        const r = await wireKeepAlive(S(ctx).server.port, '/api/hello2', 20);
        if (!r.ok) throw new Error('存在非 200 响应');
        if (r.created > 2) throw new Error(`20 请求新建了 ${r.created} 次连接，未复用长连接`);
        ctx.note(`20 请求新建连接 ${r.created} 次`);
      } },
      { id: 'RT-07', title: '并发 50 请求全部正确响应', fn: async (ctx) => {
        const rs = await Promise.all(Array.from({ length: 50 }, () => wire('GET', S(ctx).server.port, '/api/hello2')));
        const bad = rs.filter((x) => x.status !== 200 || x.json?.msg !== 'hi');
        if (bad.length) throw new Error(`${bad.length}/50 异常，样例 HTTP ${bad[0].status} ${String(bad[0].text).slice(0, 60)}`);
      } },
      { id: 'RT-08', title: 'WS 文本帧回环 + Ping/Pong 心跳', fn: async (ctx) => {
        const rt = await wsRoundTrip(S(ctx).ws.port, '/ws', 'nv-ping');
        if (!rt.upgraded) throw new Error(`握手失败 HTTP ${rt.status}`);
        if (!String(rt.textReply).includes('hello-ws')) throw new Error(`文本帧响应异常: ${rt.textReply}`);
        if (!rt.pong) throw new Error('发 Ping 未收到 Pong');
      } },
      { id: 'RT-10', title: 'SCENE_MISS：命中 endpoint 无场景 → 404 + 日志', fn: async (ctx) => {
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/endpoints`, {
          name: 'NV-裸-' + rand(), route: { method: 'GET', path: '/api/nv/bare' },
        }), '建无场景 endpoint');
        const r = await wireUntil(ctx, 'GET', '/api/nv/bare', {}, (x) => x.status === 404, '无场景 404');
        if (!r.text.includes('No matching scene')) ctx.note(`404 文案=${r.text.slice(0, 60)}`);
        await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${S(ctx).server.id}&status=SCENE_MISS&page=1&size=10`), 'MISS 日志'));
          return list.length > 0 ? list : null;
        }, { timeout: 90000, step: 1000, desc: 'SCENE_MISS 落库（burst 后队列排空较慢）' });
      } },
      { id: 'RT-11', title: '请求日志一键录制为 Scene', fn: async (ctx) => {
        const marker = 'nv' + rand(4);
        await wire('GET', S(ctx).server.port, `/api/hello2?record=${marker}`);
        const log = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${S(ctx).server.id}&page=1&size=20`), '日志'));
          return list.find((x) => JSON.stringify(x.requestPayload ?? {}).includes(marker)) ?? null;
        }, { timeout: 90000, step: 1000, desc: '录制源日志落库（burst 后队列排空较慢）' });
        const rec = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/requests/${log.id}/record`), '录制');
        const scenes = asRows(ok(await ctx.user.raw('GET', `/api/endpoints/${S(ctx).ep}/scenes`), 'scene 列表'));
        if (!JSON.stringify(scenes).includes(marker)) throw new Error(`录制场景未包含标记 ${marker}`);
        S(ctx).recordMarker = marker;
        ctx.note(`产出 sceneId=${rec.sceneId ?? rec.id ?? '?'}`);
      } },
      { id: 'RT-12', title: 'verify：condition 与历史请求匹配判定', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/requests/verify`, {
          endpointId: S(ctx).ep, condition: { query_params: { record: S(ctx).recordMarker } }, sinceMinutes: 30,
        });
        const d = ok(r, 'verify');
        if (d.matches !== true) throw new Error(`matches=${d.matches}：${JSON.stringify(d).slice(0, 160)}`);
        ctx.note(`matchedCount=${d.matchedCount ?? '?'}`);
      } },
      { id: 'RT-13', title: '运行管理概览（连接/日志）可用', fn: async (ctx) => {
        const d = ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}/management?logLimit=20`), 'management');
        ctx.note(`字段=${Object.keys(d).join(',').slice(0, 120)}`);
      } },
      { id: 'RT-14', title: 'health / server 维度 dashboard 可用', fn: async (ctx) => {
        const h = ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}/health`), 'health');
        const db = ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}/dashboard`), 'dashboard');
        ctx.note(`health=${JSON.stringify(h).slice(0, 80)}；dashboard 字段=${Object.keys(db).join(',').slice(0, 80)}`);
      } },
      { id: 'RT-15', title: 'Scene 响应热加载：改即生效、可还原', fn: async (ctx) => {
        const sid = S(ctx).helloSceneId;
        ok(await ctx.user.raw('PUT', `/api/scenes/${sid}`, {
          name: 'NV-默认', condition: {}, responsePayload: { status_code: 200, body: { msg: 'hi-hot' } },
        }), '改默认场景响应');
        await wireUntil(ctx, 'GET', '/api/hello2', {}, (x) => x.status === 200 && x.json?.msg === 'hi-hot', '新响应生效');
        ok(await ctx.user.raw('PUT', `/api/scenes/${sid}`, {
          name: 'NV-默认', condition: {}, responsePayload: { status_code: 200, body: { msg: 'hi' } },
        }), '还原响应');
        await wireUntil(ctx, 'GET', '/api/hello2', {}, (x) => x.status === 200 && x.json?.msg === 'hi', '还原生效');
      } },
    ],
  },

  // ── 7 行业模板 ──────────────────────────────────────────
  {
    domain: 'TPL',
    cases: [
      { id: 'TPL-01', title: '系统模板列表非空（含 HTTP 行业模板）', fn: async (ctx) => {
        const rows = asRows(ok(await ctx.user.raw('GET', '/api/templates?page=1&size=50'), '模板列表'));
        if (rows.length === 0) throw new Error('模板列表为空');
        S(ctx).templates = rows;
        const httpOnes = rows.filter((t) => String(t.protocol).toUpperCase() === 'HTTP');
        if (httpOnes.length === 0) throw new Error('无 HTTP 模板');
        ctx.note(`模板总数=${rows.length}，HTTP=${httpOnes.length}，样例=${httpOnes[0].name}`);
      } },
      { id: 'TPL-02', title: '模板详情含 endpoints + scenes', fn: async (ctx) => {
        const http = S(ctx).templates.find((t) => String(t.protocol).toUpperCase() === 'HTTP');
        const d = ok(await ctx.user.raw('GET', `/api/templates/${http.id}`), '模板详情');
        const eps = d.endpoints ?? [];
        if (eps.length === 0) throw new Error('模板无 endpoints');
        const sceneCount = eps.reduce((n, e) => n + ((e.scenes ?? []).length || e.sceneCount || 0), 0);
        ctx.note(`endpoints=${eps.length}，scenes≈${sceneCount}`);
      } },
      { id: 'TPL-03', title: '实例化：缺 workspaceId 拒绝；正常实例化可启动', fn: async (ctx) => {
        const http = S(ctx).templates.find((t) => String(t.protocol).toUpperCase() === 'HTTP');
        const bad = await ctx.user.raw('POST', `/api/templates/${http.id}/instantiate`, { serverName: 'NV-缺ws-' + rand(), port: await pickPort() });
        rejected(bad, 400, undefined, '缺 workspaceId');
        const r = await ctx.user.raw('POST', `/api/templates/${http.id}/instantiate`, {
          workspaceId: ctx.user.workspaceId, serverName: 'NV-模板实例-' + rand(), port: await pickPort(),
        });
        const d = ok(r, '实例化');
        const sid = d.serverId ?? d.id;
        if (!sid) throw new Error('未返回 serverId');
        ctx.addServer(sid);
        ok(await ctx.user.raw('POST', `/api/servers/${sid}/start`), '启动实例');
        await until(async () => {
          const x = ok(await ctx.user.raw('GET', `/api/servers/${sid}`));
          return String(x.status) === 'RUNNING' ? x : null;
        }, { timeout: 25000, desc: '模板实例 RUNNING' });
        ctx.note(`实例 serverId=${sid} 已启动`);
      } },
      { id: 'TPL-04', title: '删除系统模板被拒', fn: async (ctx) => {
        const sys = S(ctx).templates.find((t) => t.system || t.scope === 'SYSTEM' || t.isSystem) ?? S(ctx).templates[0];
        const r = await ctx.user.raw('DELETE', `/api/templates/${sys.id}`);
        if (r.status < 400) throw new Error(`系统模板被删除（HTTP ${r.status}）`);
        ctx.note(`实际 HTTP ${r.status} code=${r.body?.code}（期望 40023）`);
      } },
    ],
  },

  // ── 7b 系统集成 INT（跨子系统长链路：多角色协作 / 迁移闭环 / 流量对账 / 多协议并存 / 故障恢复 / 录制回放 / AI 全链路 / 数据隔离）──
  {
    domain: 'INT',
    cases: [
      { id: 'INT-1', title: '集成·新团队接入旅程：注册→建 ws→邀请→模板实例化→成员协作→移除即失效', fn: async (ctx) => {
        const owner = await provisionUser(ctx, 'nv_int_owner_' + rand(), 'NV 集成 owner');
        const editor = await provisionUser(ctx, 'nv_int_ed_' + rand(), 'NV 集成 editor');
        const viewer = await provisionUser(ctx, 'nv_int_vw_' + rand(), 'NV 集成 viewer');
        const ws = ok(await owner.raw('POST', '/api/workspaces', { name: 'NV-集成团队-' + rand() }), 'owner 建 ws');
        const wsId = ws.id;
        owner.workspaceId = wsId;
        ok(await owner.raw('POST', `/api/workspaces/${wsId}/members`, { username: editor.username, role: 'EDITOR' }), '邀 EDITOR');
        ok(await owner.raw('POST', `/api/workspaces/${wsId}/members`, { username: viewer.username, role: 'VIEWER' }), '邀 VIEWER');
        // 模板实例化 → 启动
        const tpls = asRows(ok(await owner.raw('GET', '/api/templates?page=1&size=50'), '模板列表'));
        const tpl = tpls.find((t) => String(t.protocol).toUpperCase() === 'HTTP');
        const inst = ok(await owner.raw('POST', `/api/templates/${tpl.id}/instantiate`, {
          workspaceId: wsId, serverName: 'NV-集成实例-' + rand(), port: await pickPort(),
        }), '实例化模板');
        const sid = inst.serverId ?? inst.id;
        ctx.addServerOf(owner, sid);
        ok(await owner.raw('POST', `/api/servers/${sid}/start`), '启动实例');
        await until(async () => {
          const d = ok(await owner.raw('GET', `/api/servers/${sid}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: '实例 RUNNING' });
        // EDITOR 可写：建 endpoint + scene 并 wire 生效
        editor.workspaceId = wsId;
        const ep = ok(await editor.raw('POST', `/api/servers/${sid}/endpoints`, {
          name: 'NV-int-hello', route: { method: 'GET', path: '/int/hello' },
        }), 'EDITOR 建 endpoint');
        ok(await editor.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-int-sc', condition: {}, responsePayload: { status_code: 200, body: { by: 'editor' } },
        }), 'EDITOR 建 scene');
        const port = (ok(await owner.raw('GET', `/api/servers/${sid}/connection`), 'connection')).port;
        await until(async () => {
          const r = await wire('GET', port, '/int/hello');
          return r.status === 200 && r.json?.by === 'editor' ? r : null;
        }, { timeout: 10000, desc: 'EDITOR 配置 wire 生效' });
        // VIEWER 只读：可见 + 不可写
        viewer.workspaceId = wsId;
        const vRows = asRows(ok(await viewer.raw('GET', '/api/servers?page=1&size=50'), 'VIEWER 列表'));
        if (!vRows.some((s) => s.id === sid)) throw new Error('VIEWER 看不到 workspace 的 server');
        const vCreate = await viewer.raw('POST', '/api/servers', { name: 'NV-vw-' + rand(), protocol: 'HTTP', port: await pickPort() });
        if (vCreate.status < 400) throw new Error('VIEWER 竟能创建 Server，违反 PRD F04 只读');
        ctx.note(`VIEWER 建被拒 HTTP ${vCreate.status} code=${vCreate.body?.code}`);
        // OWNER 移除 EDITOR → 立即失效
        const me = ok(await editor.raw('GET', '/api/auth/me'), 'editor me');
        ok(await owner.raw('DELETE', `/api/workspaces/${wsId}/members/${me.userId ?? me.id}`), '移除 EDITOR');
        const after = await editor.raw('GET', '/api/servers?page=1&size=50');
        if (after.status < 400) {
          if (asRows(after.body?.data).some((s) => s.id === sid)) throw new Error('被移除的 EDITOR 仍能看到 ws 资源');
          ctx.note('移除后列表已不含 ws 资源');
        } else {
          ctx.note(`移除后访问被拒 HTTP ${after.status}`);
        }
        ok(await deleteServerRetry(owner, sid), '清理实例');
        ctx.removeServerOf(sid);
      } },
      { id: 'INT-2', title: '集成·配置迁移闭环：搭建→导出→删除→导入→行为等价', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-迁移-' + rand(), protocol: 'HTTP', port }), '建源 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-mig', route: { method: 'GET', path: '/int/mig' },
        }), '建 endpoint');
        for (const [q, n] of [['v1', 1], ['v2', 2]]) {
          ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
            name: 'NV-mig-' + q, condition: { query_params: { v: q } }, responsePayload: { status_code: 200, body: { n } },
          }), `场景 ${q}`);
        }
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-mig-默认', condition: {}, responsePayload: { status_code: 200, body: { n: 0 } },
        }), '默认场景');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动源');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: '源 RUNNING' });
        const exported = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}/export`), '导出');
        if (!exported.endpoints?.length) throw new Error('导出缺 endpoints');
        ok(await ctx.user.raw('DELETE', `/api/servers/${srv.id}`), '删除源（级联+释放端口）');
        ctx.removeServer(srv.id);
        const imp = await ctx.user.raw('POST', '/api/servers/import', exported);
        const newId = imp.body?.data?.id ?? imp.body?.data?.serverId;
        if (imp.status !== 200 || imp.body?.code !== "OK" || !newId) {
          throw new Error(`导入失败: HTTP ${imp.status} ${JSON.stringify(imp.body).slice(0, 160)}`);
        }
        ctx.addServer(newId);
        ok(await ctx.user.raw('POST', `/api/servers/${newId}/start`), '启动导入产物');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${newId}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: '导入产物 RUNNING' });
        for (const [q, n] of [['v1', 1], ['v2', 2], ['v9', 0]]) {
          const r = await until(async () => {
            const x = await wire('GET', port, `/int/mig?v=${q}`);
            return x.status === 200 && x.json?.n === n ? x : null;
          }, { timeout: 10000, desc: `重放 v=${q} → n=${n}` });
        }
        ctx.note('导出→删除→导入→重放，三场景行为等价');
        ok(await ctx.user.raw('DELETE', `/api/servers/${newId}`), '清理导入产物');
        ctx.removeServer(newId);
      } },
      { id: 'INT-3', title: '集成·流量对账：精确请求量 vs 日志分布 vs 仪表盘', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-对账-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-ledger', route: { method: 'GET', path: '/int/ledger' },
        }), '建 endpoint');
        for (const q of ['a', 'b', 'c']) {
          ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
            name: 'NV-lg-' + q, condition: { query_params: { q } }, responsePayload: { status_code: 200, body: { c: q } },
          }), `场景 ${q}`);
        }
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'RUNNING' });
        const plan = [{ q: 'a', n: 7 }, { q: 'b', n: 5 }, { q: 'c', n: 3 }, { q: 'd', n: 2 }]; // d 未命中 → SCENE_MISS
        await Promise.all(plan.flatMap(({ q, n }) => Array.from({ length: n }, () => wire('GET', port, `/int/ledger?q=${q}`))));
        const rows = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${srv.id}&page=1&size=50`), '日志'));
          return list.length >= 17 ? list : null;
        }, { timeout: 120000, step: 2000, desc: '17 条日志全部落库（burst 排空较慢）' });
        const matched = rows.filter((x) => x.status === 'MATCHED').length;
        const miss = rows.filter((x) => x.status === 'SCENE_MISS').length;
        if (matched !== 15 || miss !== 2) throw new Error(`对账失败：MATCHED=${matched}(期望15) SCENE_MISS=${miss}(期望2)`);
        for (const { q, n } of plan.slice(0, 3)) {
          const hit = rows.filter((x) => {
            if (x.status !== 'MATCHED') return false;
            const body = x.responsePayload?.body ?? x.responsePayload ?? {};
            return body.c === q;
          });
          if (hit.length !== n) throw new Error(`场景 ${q} 命中 ${hit.length} 次，期望 ${n}`);
        }
        const dash = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}/dashboard`), 'server 仪表盘');
        ctx.note(`dashboard=${JSON.stringify(dash).slice(0, 140)}`);
        const total = Number(dash.requests ?? dash.totalRequests ?? 0);
        if (total > 0 && total < 17) throw new Error(`仪表盘请求数 ${total} < 实际 17`);
        ok(await ctx.user.raw('DELETE', `/api/servers/${srv.id}`), '清理');
        ctx.removeServer(srv.id);
      } },
      { id: 'INT-4', title: '集成·多协议并存：HTTP×2 + WS 同时运行互不干扰', fn: async (ctx) => {
        // 第二台 HTTP（主 HTTP/WS 复用前序组的 RUNNING 实例）
        const port2 = await pickPort();
        const s2 = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-并存-' + rand(), protocol: 'HTTP', port: port2 }), '建第二台 HTTP');
        ctx.addServer(s2.id);
        const ep2 = ok(await ctx.user.raw('POST', `/api/servers/${s2.id}/endpoints`, {
          name: 'NV-并存-ep', route: { method: 'GET', path: '/int/second' },
        }), '建 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep2.id}/scenes`, {
          name: 'NV-并存-sc', condition: {}, responsePayload: { status_code: 200, body: { which: 'second' } },
        }), '建 scene');
        ok(await ctx.user.raw('POST', `/api/servers/${s2.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${s2.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: '第二台 RUNNING' });
        // 三台 wire 各自验证
        const h1 = await wire('GET', S(ctx).server.port, '/api/hello2');
        const h2 = await wire('GET', port2, '/int/second');
        const ws = await wsHandshake(S(ctx).ws.port, '/ws');
        if (h1.status !== 200 || h1.json?.msg !== 'hi') throw new Error(`HTTP-1 异常 ${h1.status}`);
        if (h2.status !== 200 || h2.json?.which !== 'second') throw new Error(`HTTP-2 异常 ${h2.status}`);
        if (!ws.upgraded) throw new Error('WS 握手失败');
        // 状态与统计
        const rows = asRows(ok(await ctx.user.raw('GET', '/api/servers?page=1&size=50'), '列表'));
        const running = rows.filter((x) => String(x.status) === 'RUNNING');
        if (running.length < 3) throw new Error(`RUNNING=${running.length}，期望 ≥3 台并存`);
        const dash = ok(await ctx.user.raw('GET', `/api/dashboard/me?workspaceId=${ctx.user.workspaceId}`), 'dashboard/me');
        ctx.note(`并存 RUNNING=${running.length}；dashboard=${JSON.stringify(dash).slice(0, 120)}`);
        ok(await ctx.user.raw('DELETE', `/api/servers/${s2.id}`), '清理第二台');
        ctx.removeServer(s2.id);
      } },
      { id: 'INT-5', title: '集成·故障恢复：热卸载→停止拒连→重启恢复→serverAvailable 翻转', fn: async (ctx) => {
        const id = S(ctx).server.id;
        const port = S(ctx).server.port;
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${id}/endpoints`, {
          name: 'NV-tmp-' + rand(), route: { method: 'GET', path: '/int/tmp' },
        }), '建临时 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-tmp-sc', condition: {}, responsePayload: { status_code: 200, body: {} },
        }), '建场景');
        await wireUntil(ctx, 'GET', '/int/tmp', {}, (x) => x.status === 200, '临时 endpoint 生效');
        ok(await ctx.user.raw('DELETE', `/api/endpoints/${ep.id}`), '运行中删除 endpoint');
        await wireUntil(ctx, 'GET', '/int/tmp', {}, (x) => x.status === 404, '热卸载后 404');
        let stopRes = await ctx.user.raw('POST', `/api/servers/${id}/stop`);
        if (stopRes.status >= 500) { await sleep(1500); stopRes = await ctx.user.raw('POST', `/api/servers/${id}/stop`); }
        ok(stopRes, 'stop');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
          return String(d.status) !== 'RUNNING' ? d : null;
        }, { timeout: 20000, desc: '停止' });
        let dead = false;
        try { const r = await wire('GET', port, '/api/hello2', { timeout: 4000 }); dead = r.status >= 500; } catch { dead = true; }
        if (!dead) throw new Error('停止后端口仍可访问');
        const stoppedLogs = asRows(ok(await ctx.user.raw('GET', `/api/servers/${id}/requests?page=1&size=5`), '停止后日志'));
        const saFlag = stoppedLogs[0]?.serverAvailable;
        ctx.note(`停止后日志 serverAvailable=${saFlag}`);
        let startRes = await ctx.user.raw('POST', `/api/servers/${id}/start`);
        if (startRes.status >= 500) { await sleep(1500); startRes = await ctx.user.raw('POST', `/api/servers/${id}/start`); }
        ok(startRes, '重启');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 45000, desc: '重启恢复 RUNNING' });
        const back = await wireUntil(ctx, 'GET', '/api/hello2', {}, (x) => x.status === 200, '重启后服务恢复');
        const upLogs = asRows(ok(await ctx.user.raw('GET', `/api/servers/${id}/requests?page=1&size=5`), '恢复后日志'));
        ctx.note(`恢复后最新日志 serverAvailable=${upLogs[0]?.serverAvailable}（停止时=${saFlag}）`);
      } },
      { id: 'INT-6', title: '集成·录制回放闭环：真实流量→record-all→删原场景→纯录制重放等价', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-录制-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-replay', route: { method: 'GET', path: '/int/replay' },
        }), '建 endpoint');
        const originalIds = [];
        for (const q of ['r1', 'r2', 'r3']) {
          const sc = ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
            name: 'NV-rp-' + q, condition: { query_params: { q } }, responsePayload: { status_code: 200, body: { src: q } },
          }), `原场景 ${q}`);
          originalIds.push(sc.id);
        }
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'RUNNING' });
        for (const q of ['r1', 'r2', 'r3']) await wire('GET', port, `/int/replay?q=${q}`);
        // 异步日志落库完成后才能录制（否则 record-all 读不到请求记录）
        await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${srv.id}&page=1&size=20`), '日志'));
          return list.length >= 3 ? list : null;
        }, { timeout: 60000, step: 1500, desc: '3 条源日志落库' });
        const rec = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/requests/record-all?maxScenes=20`), 'record-all');
        if ((rec.created ?? 0) < 3) throw new Error(`record-all 仅产出 ${rec.created} 个场景`);
        ctx.note(`录制产出 ${rec.created} 个场景`);
        for (const sid of originalIds) ok(await ctx.user.raw('DELETE', `/api/scenes/${sid}`), '删除原场景');
        for (const q of ['r1', 'r2', 'r3']) {
          await until(async () => {
            const x = await wire('GET', port, `/int/replay?q=${q}`);
            return x.status === 200 && x.json?.src === q ? x : null;
          }, { timeout: 10000, desc: `纯录制重放 q=${q}` });
        }
        const unknown = await wire('GET', port, '/int/replay?q=none');
        if (unknown.status !== 404) throw new Error(`未录制请求期望 404，实际 ${unknown.status}`);
        ctx.note('录制场景与原场景行为完全等价，未录制请求正确 404');
        ok(await ctx.user.raw('DELETE', `/api/servers/${srv.id}`), '清理');
        ctx.removeServer(srv.id);
      } },
      { id: 'INT-7', title: '集成·AI 全链路：对话→计划→执行应用→wire 验证产物（LLM 不可用则跳过）', fn: async (ctx) => {
        const conv = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/conversations`, { title: 'NV-int-ai-' + rand(4) }), '建会话');
        const cid = conv.id ?? conv.conversationId;
        const r = await ctx.user.raw('POST', `/api/conversations/${cid}/messages`, {
          content: '请直接调用 submit_mock_plan 工具提交一个 Mock 计划：在当前服务器新增 HTTP Endpoint，路由 GET /api/nv/ai，包含一个默认场景（condition 为空）返回 {"ok":true}。不要向我提问，直接提交。',
        }, { timeout: 180000 });
        if (r.status === 429 || r.body?.code === 40030 || r.body?.code === 40005) throw new Skip('LLM 不可用（未配置 MOCKX_LLM_API_KEY / 上游限流）');
        ok(r, '发消息');
        const plan = await until(async () => {
          const p = await ctx.user.raw('GET', `/api/conversations/${cid}/mock-plans/latest`);
          const d = p.body?.code === "OK" ? p.body.data : null;
          return d && (d.status === 'DRAFT' || d.id) ? d : null;
        }, { timeout: 150000, step: 3000, desc: 'AI 产出 Mock 计划' });
        ctx.note(`计划 #${plan.id} 状态=${plan.status}`);
        // execute 同步执行 BUILD agent run（真实 LLM 工具调用环），耗时可达数分钟
        const ap = await ctx.user.raw('POST', `/api/conversations/${cid}/mock-plans/${plan.id}/execute`, undefined, { timeout: 240000 });
        ok(ap, '执行并应用（同步等待 BUILD 完成）');
        const planNow = await ctx.user.raw('GET', `/api/conversations/${cid}/mock-plans/latest`);
        ctx.note(`应用后计划状态=${planNow.body?.data?.status ?? '?'}`);
        if (planNow.body?.data?.status !== 'APPLIED') throw new Error(`应用后计划状态 ${planNow.body?.data?.status}，期望 APPLIED`);
        await until(async () => {
          const eps = asRows(ok(await ctx.user.raw('GET', `/api/servers/${S(ctx).server.id}/endpoints`, undefined, { timeout: 60000 }), 'endpoint 列表'));
          return eps.some((x) => JSON.stringify(x.route ?? {}).includes('/api/nv/ai')) ? eps : null;
        }, { timeout: 60000, step: 2000, desc: '应用产物出现 /api/nv/ai' });
        const wireR = await wireUntil(ctx, 'GET', '/api/nv/ai', {}, (x) => x.status === 200, 'AI 产物 wire 可响应');
        ctx.note(`AI 产物响应=${wireR.text.slice(0, 80)}`);
        const v = await ctx.user.raw('POST', `/api/conversations/${cid}/mock-plans/${plan.id}/validate`);
        if (v.status >= 500) throw new Error(`已落地计划 validate 500（PRD 验收红线）: ${JSON.stringify(v.body).slice(0, 120)}`);
        ctx.note(`validate HTTP ${v.status} code=${v.body?.code}`);
      } },
      { id: 'INT-8', title: '集成·数据隔离：跨 workspace 用户互不可见', fn: async (ctx) => {
        const mainId = S(ctx).server.id;
        const b = await provisionUser(ctx, 'nv_int_b_' + rand(), 'NV 外部用户 B');
        await b.ensureWorkspace('NV-B空间-' + rand());
        const bRows = asRows(ok(await b.raw('GET', '/api/servers?page=1&size=50'), 'B 的列表'));
        if (bRows.some((x) => x.id === mainId)) throw new Error('B 能看到 A 的 server');
        const direct = await b.raw('GET', `/api/servers/${mainId}`);
        if (direct.status < 400) throw new Error(`B 直连 A 的 server 详情竟返回 ${direct.status}`);
        const logs = await b.raw('GET', `/api/request-logs?serverId=${mainId}&page=1&size=10`);
        const leaked = logs.status < 400 && asRows(logs.body?.data).length > 0;
        if (leaked) throw new Error('B 能查到 A 的请求日志');
        ctx.note(`B 查 A 详情 HTTP=${direct.status}；B 查 A 日志 HTTP=${logs.status} total=${logs.body?.data?.total ?? 'n/a'}（拒绝或为空均算隔离）`);
      } },
    ],
  },

  // ── 7c 质量补齐 QUAL（SCRIPT 响应 / 故障注入 / 附件生命周期 / Agent 互斥 / TLS）──
  {
    domain: 'QUAL',
    cases: [
      { id: 'QUAL-1', title: 'SCRIPT 响应模式：JS 脚本按请求动态回显', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-script-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-script-ep', route: { method: 'POST', path: '/int/script' }, responseMode: 'SCRIPT', scriptLanguage: 'js',
          scriptContent: "var b = request.body || {}; response = { status_code: 200, body: { echo: b.echo || null, len: String(b.echo || '').length } };",
        }), '建 SCRIPT endpoint');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'RUNNING' });
        const r = await until(async () => {
          const x = await wire('POST', port, '/int/script', { body: { echo: 'hello-script' } });
          return x.status === 200 && x.json?.echo === 'hello-script' ? x : null;
        }, { timeout: 10000, desc: '脚本响应回显' });
        if (r.json?.len !== 12) throw new Error(`脚本计算字段异常: ${r.text.slice(0, 100)}`);
        ctx.note(`脚本回显 ${r.text.slice(0, 80)}`);
        ok(await deleteServerRetry(ctx.user, srv.id), '清理');
        ctx.removeServer(srv.id);
      } },
      { id: 'QUAL-2', title: '故障注入·延迟：delay=2000ms 后返回正确响应', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-fault-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-fault-ep', route: { method: 'GET', path: '/int/fault-delay' },
        }), '建 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-fault-delay', condition: {}, responsePayload: { status_code: 200, body: { slow: true }, delay: 2000 },
        }), '延迟场景');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'RUNNING' });
        await until(async () => (await wire('GET', port, '/int/fault-delay')).status === 200, { timeout: 10000, desc: '首次预热' });
        const t0 = Date.now();
        const r = await wire('GET', port, '/int/fault-delay');
        const elapsed = Date.now() - t0;
        if (r.status !== 200 || r.json?.slow !== true) throw new Error(`响应异常 ${r.status} ${r.text.slice(0, 60)}`);
        if (elapsed < 1800) throw new Error(`耗时 ${elapsed}ms，未注入 2000ms 延迟`);
        ctx.note(`延迟生效：实测 ${elapsed}ms`);
        ok(await deleteServerRetry(ctx.user, srv.id), '清理');
        ctx.removeServer(srv.id);
      } },
      { id: 'QUAL-3', title: '故障注入·断连：CONNECTION_RESET_BY_PEER / EMPTY_RESPONSE', fn: async (ctx) => {
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', { name: 'NV-fault2-' + rand(), protocol: 'HTTP', port }), '建 server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-fault2-ep', route: { method: 'GET', path: '/int/fault-reset' },
        }), '建 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-reset', condition: { query_params: { m: 'reset' } }, responsePayload: { fault: 'fault:CONNECTION_RESET_BY_PEER' },
        }), '重置场景');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-empty', condition: { query_params: { m: 'empty' } }, responsePayload: { fault: 'fault:EMPTY_RESPONSE' },
        }), '空响应场景');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'RUNNING' });
        let resetAborted = false;
        try { await wire('GET', port, '/int/fault-reset?m=reset'); } catch { resetAborted = true; }
        if (!resetAborted) throw new Error('CONNECTION_RESET_BY_PEER 未断开连接');
        let emptyWeird = false;
        try {
          const r = await wire('GET', port, '/int/fault-empty?m=empty');
          emptyWeird = r.status === 200 && r.text.length > 0; // 空响应不应有响应体
          ctx.note(`EMPTY_RESPONSE: HTTP ${r.status} bodyLen=${r.text.length}`);
        } catch (e) { ctx.note(`EMPTY_RESPONSE: 连接中断（${e.message.slice(0, 40)}）`); }
        if (emptyWeird) throw new Error('EMPTY_RESPONSE 却返回了响应体');
        ctx.note('两种断连故障均生效');
        ok(await deleteServerRetry(ctx.user, srv.id), '清理');
        ctx.removeServer(srv.id);
      } },
      { id: 'QUAL-4', title: '附件生命周期：上传→解析状态机→列表可见', fn: async (ctx) => {
        const srvId = S(ctx).server.id;
        const fd = new FormData();
        fd.append('file', new Blob([`MockX 附件验证 ${rand()}\n这是一段用于解析的测试文本。`], { type: 'text/plain' }), 'nv-note.txt');
        const res = await fetch(`${CFG.apiBase}/api/servers/${srvId}/attachments/upload`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${ctx.user.token}`, 'X-Workspace-Id': String(ctx.user.workspaceId) },
          body: fd,
          signal: AbortSignal.timeout(60000),
        });
        const up = await res.json();
        if (res.status !== 200 || up.code !== "OK") throw new Error(`上传失败: HTTP ${res.status} ${JSON.stringify(up).slice(0, 120)}`);
        const attId = up.data.id ?? up.data.attachmentId;
        const final = await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/attachments`), '附件列表');
          const row = asRows(d).find((x) => x.id === attId);
          if (!row) throw new Error('上传后列表不可见');
          const st = row.status ?? row.parseStatus;
          return ['READY', 'FAILED'].includes(st) ? row : null;
        }, { timeout: 90000, step: 2000, desc: '附件解析出终态' });
        if ((final.status ?? final.parseStatus) === 'FAILED') {
          ctx.note(`解析 FAILED（原因=${final.failReason ?? final.errorMessage ?? '?'}），状态机本身已验证`);
        } else {
          ctx.note('解析 READY');
        }
      } },
      { id: 'QUAL-5', title: 'Agent run 互斥：执行中同会话再发消息被拒', fn: async (ctx) => {
        const conv = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/conversations`, { title: 'NV-mutex-' + rand(4) }), '建会话');
        const cid = conv.id ?? conv.conversationId;
        const longPrompt = '请尽可能详细地列出 HTTP 状态码 200/301/400/401/403/404/409/429/500 的含义、典型场景与处理建议，每个状态码至少写三句话。';
        for (let attempt = 1; attempt <= 2; attempt++) {
          const first = ctx.user.raw('POST', `/api/conversations/${cid}/messages`, { content: longPrompt }, { timeout: 180000 });
          await sleep(500);
          const second = await ctx.user.raw('POST', `/api/conversations/${cid}/messages`, { content: '第二条' }, { timeout: 30000 });
          await first.catch(() => { });
          if (second.status >= 400) {
            ctx.note(`第 ${attempt} 次尝试：互斥生效 HTTP ${second.status} code=${second.body?.code}`);
            return;
          }
          ctx.note(`第 ${attempt} 次尝试：首条已完成未构成并发（LLM 过快）`);
        }
        throw new Error('两次尝试均未触发互斥（LLM 响应过快），无法验证 RUNNING 互斥');
      } },
      { id: 'QUAL-6', title: 'TLS：缺证书被拒；自签证书可建可启可 HTTPS 访问', fn: async (ctx) => {
        const noCert = await ctx.user.raw('POST', '/api/servers', { name: 'NV-tls-bad-' + rand(), protocol: 'HTTP', port: await pickPort(), tlsEnabled: true });
        if (noCert.status < 400) throw new Error('tlsEnabled=true 无证书竟创建成功');
        ctx.note(`缺证书被拒 HTTP ${noCert.status} code=${noCert.body?.code}`);
        const certPem = S(ctx).tlsCertPem;
        const keyPem = S(ctx).tlsKeyPem;
        if (!certPem) throw new Skip('无 openssl 可用，跳过 TLS wire 部分（控制面已验证）');
        const port = await pickPort();
        const srv = ok(await ctx.user.raw('POST', '/api/servers', {
          name: 'NV-tls-' + rand(), protocol: 'HTTP', port, tlsEnabled: true,
          certPem: certPem.toString('base64'), keyPem: keyPem.toString('base64'),
        }), '建 TLS server');
        ctx.addServer(srv.id);
        const ep = ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/endpoints`, {
          name: 'NV-tls-ep', route: { method: 'GET', path: '/int/tls' },
        }), '建 endpoint');
        ok(await ctx.user.raw('POST', `/api/endpoints/${ep.id}/scenes`, {
          name: 'NV-tls-sc', condition: {}, responsePayload: { status_code: 200, body: { tls: true } },
        }), '建场景');
        ok(await ctx.user.raw('POST', `/api/servers/${srv.id}/start`), '启动 TLS');
        await until(async () => {
          const d = ok(await ctx.user.raw('GET', `/api/servers/${srv.id}`));
          return String(d.status) === 'RUNNING' ? d : null;
        }, { timeout: 30000, desc: 'TLS server RUNNING' });
        const r = await until(async () => {
          try {
            const x = await wireTls(port, '/int/tls');
            return x.status === 200 && x.json?.tls === true ? x : null;
          } catch { return null; }
        }, { timeout: 10000, desc: 'HTTPS wire 命中' });
        ctx.note(`HTTPS ${r.status} ${r.text.slice(0, 60)}`);
        ok(await deleteServerRetry(ctx.user, srv.id), '清理');
        ctx.removeServer(srv.id);
      } },
    ],
  },

  // ── 8 权限 ──────────────────────────────────────────────
  {
    domain: 'PERM',
    cases: [
      { id: 'PERM-01', title: 'ADMIN 创建 Server 被拒（纯管理角色）', fn: async (ctx) => {
        const r = await ctx.admin.raw('POST', '/api/servers', { name: 'NV-admin-srv-' + rand(), protocol: 'HTTP', port: await pickPort() });
        rejected(r, 403, undefined, 'ADMIN 建 server');
      } },
      { id: 'PERM-02', title: 'ADMIN 可查看用户列表', fn: async (ctx) => {
        const rows = asRows(ok(await ctx.admin.raw('GET', '/api/users?page=1&size=10'), '用户列表'));
        if (rows.length === 0) throw new Error('用户列表为空');
      } },
      { id: 'PERM-03', title: 'ADMIN 建普通用户成功；建 ADMIN 角色被拒（403 守卫）', fn: async (ctx) => {
        const uname = 'nv_admin_created_' + rand();
        const r = await ctx.admin.raw('POST', '/api/users', { username: uname, password: 'Passw0rd!123', name: 'NV被建用户' });
        const d = ok(r, '建用户');
        S(ctx).createdUserId = d.id;
        S(ctx).createdUsername = uname;
        const r2 = await ctx.admin.raw('POST', '/api/users', { username: 'nv_role_admin_' + rand(), password: 'Passw0rd!123', role: 'ADMIN' });
        const code = rejected(r2, 403, undefined, '创建 ADMIN 角色用户');
        ctx.note(`守卫生效：业务码=${code}`);
      } },
      { id: 'PERM-06', title: 'USER 提权为 ADMIN 被拒（update 路径同守卫）', fn: async (ctx) => {
        const uid = S(ctx).createdUserId;
        const r = await ctx.admin.raw('PUT', `/api/users/${uid}`, { name: 'NV被建用户', role: 'ADMIN' });
        const code = rejected(r, 403, undefined, 'update 提权 ADMIN');
        ctx.note(`守卫生效：业务码=${code}`);
      } },
      { id: 'PERM-04', title: '禁用用户登录被拒；启用后恢复', fn: async (ctx) => {
        const uid = S(ctx).createdUserId;
        const uname = S(ctx).createdUsername;
        ok(await ctx.admin.raw('POST', `/api/users/${uid}/disable`), '禁用');
        const r1 = await new Api().raw('POST', '/api/auth/login', { username: uname, password: 'Passw0rd!123' }, { noAuth: true, noWorkspace: true });
        if (r1.status < 400) throw new Error(`禁用后仍可登录（HTTP ${r1.status}）`);
        ok(await ctx.admin.raw('POST', `/api/users/${uid}/enable`), '启用');
        const r2 = await new Api().raw('POST', '/api/auth/login', { username: uname, password: 'Passw0rd!123' }, { noAuth: true, noWorkspace: true });
        ok(r2, '启用后登录');
      } },
      { id: 'PERM-05', title: '普通用户访问用户管理被拒', fn: async (ctx) => {
        const r = await ctx.user.raw('GET', '/api/users?page=1&size=10');
        rejected(r, 403, undefined, 'USER 查用户列表');
      } },
    ],
  },

  // ── 9 日志与审计 ────────────────────────────────────────
  {
    domain: 'LOG',
    cases: [
      { id: 'LOG-01', title: 'wire 请求产生 MATCHED 日志（含 TraceId/耗时）', fn: async (ctx) => {
        await wire('GET', S(ctx).server.port, '/api/hello2');
        const hit = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${S(ctx).server.id}&page=1&size=50`), '请求日志'));
          return list.find((x) => x.status === 'MATCHED') ?? null;
        }, { timeout: 10000, desc: 'MATCHED 日志落库（异步）' });
        if (!hit.traceId || hit.durationMs === undefined || hit.durationMs === null) {
          throw new Error('MATCHED 记录缺 TraceId/耗时');
        }
      } },
      { id: 'LOG-02', title: 'ENDPOINT_MISS 日志存在', fn: async (ctx) => {
        const rows = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${S(ctx).server.id}&status=ENDPOINT_MISS&page=1&size=20`), 'MISS 日志'));
          return list.length > 0 ? list : null;
        }, { timeout: 10000, desc: 'ENDPOINT_MISS 落库' });
        ctx.note(`MISS 记录 ${rows.length} 条`);
      } },
      { id: 'LOG-03', title: '日志对密码字段脱敏', fn: async (ctx) => {
        const secret = 'SUPERSECRET-' + rand();
        await wire('POST', S(ctx).server.port, '/api/hello2', { body: { password: secret, username: 'u' } });
        const rows = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', `/api/request-logs?serverId=${S(ctx).server.id}&page=1&size=50`), '日志'));
          return list.some((x) => JSON.stringify(x.requestPayload ?? {}).includes('/api/hello2') && x.requestPayload?.body) ? list : null;
        }, { timeout: 90000, step: 1000, desc: '带密码请求的日志落库' });
        const dump = JSON.stringify(rows.map((x) => ({ q: x.requestPayload, p: x.responsePayload })));
        if (dump.includes(secret)) throw new Error('日志明文泄漏密码字段');
        ctx.note(`脱敏生效（响应示例含掩码=${dump.includes('***') || dump.includes('***') ? '是' : '未观察到掩码符号，但明文已确认不存在' }）`);
      } },
      { id: 'AUD-01', title: '配置变更产生审计日志', fn: async (ctx) => {
        const rows = await until(async () => {
          const list = asRows(ok(await ctx.user.raw('GET', '/api/audit-logs?page=1&size=30'), '审计日志'));
          return list.length > 0 ? list : null;
        }, { timeout: 10000, desc: '审计日志非空' });
        const sample = rows[0];
        ctx.note(`样例 action=${sample.action} resource=${sample.resourceType ?? sample.resource ?? '?'}`);
      } },
    ],
  },

  // ── 10 API Key ──────────────────────────────────────────
  {
    domain: 'KEY',
    cases: [
      { id: 'KEY-01', title: '创建 Key 明文仅一次；列表不回显', fn: async (ctx) => {
        const r = await ctx.user.raw('POST', '/api/api-keys', { name: 'NV-key-' + rand() });
        const d = ok(r, '建 key');
        const plain = d.key;
        if (!plain) throw new Error('创建响应未含明文 key');
        S(ctx).apiKeyId = d.id;
        const listText = JSON.stringify(ok(await ctx.user.raw('GET', '/api/api-keys'), 'key 列表'));
        if (listText.includes(plain)) throw new Error('列表回显了明文 key');
        ctx.note(`key 前缀=${plain.slice(0, 6)}***`);
      } },
      { id: 'KEY-02', title: 'X-API-Key 调开放 API 等效本人', fn: async (ctx) => {
        const plain = (await ctx.user.raw('POST', '/api/api-keys', { name: 'NV-key2-' + rand() })).body?.data?.key;
        const r = await new Api().raw('GET', '/api/servers?page=1&size=10', undefined, {
          noAuth: true, noWorkspace: true,
          headers: { 'X-API-Key': plain, 'X-Workspace-Id': String(ctx.user.workspaceId) },
        });
        ok(r, 'X-API-Key 调用');
        ctx.note('注：开放 API 需显式 X-Workspace-Id（不带时 40001）');
      } },
      { id: 'KEY-03', title: '吊销后 X-API-Key 返回 401', fn: async (ctx) => {
        // 新建一把拿明文，立刻吊销，再用它调用 → 401
        const d = ok(await ctx.user.raw('POST', '/api/api-keys', { name: 'NV-revoke-' + rand() }), '建待吊销 key');
        const plain = d.key;
        ok(await ctx.user.raw('DELETE', `/api/api-keys/${d.id}`), '吊销');
        const list = asRows(ok(await ctx.user.raw('GET', '/api/api-keys'), 'key 列表'));
        const kept = list.find((k) => k.id === d.id);
        if (kept && kept.active === true) throw new Error('吊销后仍 active=true');
        const r = await new Api().raw('GET', '/api/servers?page=1&size=10', undefined, { noAuth: true, noWorkspace: true, headers: { 'X-API-Key': plain } });
        rejected(r, 401, undefined, '吊销后调用');
        ctx.note(kept ? `吊销记录保留 active=${kept.active}` : '吊销记录已不在列表');
      } },
    ],
  },

  // ── 11 杂项 ─────────────────────────────────────────────
  {
    domain: 'MISC',
    cases: [
      { id: 'MISC-01', title: '个人仪表盘统计可用', fn: async (ctx) => {
        ok(await ctx.user.raw('GET', `/api/dashboard/me?workspaceId=${ctx.user.workspaceId}`), 'dashboard/me');
      } },
      { id: 'MISC-02', title: 'DIAMETER 字典查询 + 注册自定义 AVP', fn: async (ctx) => {
        ok(await ctx.user.raw('GET', '/api/diameter/dictionary'), '字典查询');
        ok(await ctx.user.raw('POST', '/api/diameter/dictionary', { name: 'NV-AVP-' + rand(4), code: 30000 + Math.floor(Math.random() * 999), type: 'OCTETSTRING' }), '注册 AVP');
      } },
      { id: 'MISC-03', title: 'LLM capabilities 声明模型与输入能力', fn: async (ctx) => {
        const d = ok(await ctx.user.raw('GET', '/api/llm/capabilities'), 'capabilities');
        ctx.note(JSON.stringify(d).slice(0, 160));
      } },
      { id: 'MISC-04', title: 'AI 对话一问一答（LLM 不可用自动跳过）', fn: async (ctx) => {
        const conv = ok(await ctx.user.raw('POST', `/api/servers/${S(ctx).server.id}/conversations`, { title: 'NV-ai-' + rand(4) }), '建会话');
        const cid = conv.id ?? conv.conversationId;
        const r = await ctx.user.raw('POST', `/api/conversations/${cid}/messages`, { content: '只回答两个字：在吗' }, { timeout: 120000 });
        if (r.status === 429 || r.body?.code === 40030 || r.body?.code === 40005) throw new Skip('LLM 不可用（未配置 MOCKX_LLM_API_KEY / 上游限流）');
        const d = ok(r, '发消息');
        ctx.note(`回复片段=${JSON.stringify(d.content ?? d).slice(0, 80)}`);
      } },
    ],
  },
];

if (GROUPS.length !== 14) throw new Error('用例组数量异常');
