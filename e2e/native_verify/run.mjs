// MockX 原生验证 runner：node run.mjs [域过滤，如 AUTH|SRV|...]
// 零第三方依赖。用法示例：
//   node run.mjs            # 全量
//   node run.mjs AUTH SRV   # 只跑指定域
import { writeFileSync, readFileSync, mkdtempSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { execSync, execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { Api, CFG, ok, rand } from './lib.mjs';
import { GROUPS } from './cases.mjs';

const filters = process.argv.slice(2);
const groups = filters.length ? GROUPS.filter((g) => filters.includes(g.domain)) : GROUPS;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function waitForApi(timeoutMs = 180000) {
  const t0 = Date.now();
  for (;;) {
    try {
      const r = await new Api().raw('POST', '/api/auth/login', { username: CFG.adminUser, password: CFG.adminPass }, { noAuth: true, noWorkspace: true, timeout: 5000 });
      if (r.status === 200 || r.status === 401) return r.status === 200;
    } catch { /* 后端未就绪 */ }
    if (Date.now() - t0 > timeoutMs) throw new Error(`后端 ${CFG.apiBase} 在 ${timeoutMs}ms 内未就绪`);
    await sleep(2000);
  }
}

const results = [];
let currentNotes = [];

const ctx = {
  state: {},
  admin: null,
  user: null,
  editor: null,
  viewer: null,
  servers: [],
  otherServers: [], // 非 ctx.user 归属的 {api, id}，清理时用各自 api
  addServer(id) { if (id != null && !this.servers.includes(id)) this.servers.push(id); },
  removeServer(id) { this.servers = this.servers.filter((x) => x !== id); },
  addServerOf(api, id) { if (id != null && !this.otherServers.some((x) => x.id === id)) this.otherServers.push({ api, id }); },
  removeServerOf(id) { this.otherServers = this.otherServers.filter((x) => x.id !== id); },
  note(msg) { currentNotes.push(msg); },
};

/**
 * 用管理员身份创建测试账号并以其身份登录。
 * 本地注册通道（/api/auth/register）已随 V3.1 下线，管理员建号是唯一合规路径。
 */
async function ensureUser(adminApi, username, password, displayName) {
  const created = await adminApi.raw('POST', '/api/users', { username, password, name: displayName });
  if (created.status !== 200 || created.body?.code !== "OK") {
    throw new Error('管理员建号失败: ' + JSON.stringify(created.body).slice(0, 160));
  }
  const api = new Api();
  const login = await api.login(username, password);
  if (login.status !== 200 || login.body?.code !== "OK") {
    throw new Error('新建账号登录失败: ' + JSON.stringify(login.body).slice(0, 160));
  }
  return { status: login.status, body: { code: login.body.code, data: { ...login.body.data, userId: created.body.data.id } } };
}

async function setup() {
  // TLS 自签证书（openssl 可用时），供 QUAL-6 使用
  try {
    const dir = mkdtempSync(join(tmpdir(), 'nv-tls-'));
    // Windows：node spawn 'bash' 常命中 WSL bash.exe（EPERM）；改用 git 自带 openssl.exe 裸调。
    // git 的 openssl 是 MSYS 程序，会把 "-subj /CN=localhost" 转成 Windows 路径产出空 DN 证书
    // （JDK8 拒绝解析），必须以 MSYS2_ARG_CONV_EXCL='*' 禁用转换
    const kPem = join(dir, 'k.pem');
    const cPem = join(dir, 'c.pem');
    const args = ['req', '-x509', '-newkey', 'rsa:2048', '-keyout', kPem, '-out', cPem, '-days', '2', '-nodes', '-subj', '/CN=localhost'];
    const env = { ...process.env, MSYS2_ARG_CONV_EXCL: '*' };
    let opensslDone = false;
    if (process.platform !== 'win32') {
      execFileSync('openssl', args, { stdio: 'pipe', timeout: 20000, env });
      opensslDone = true;
    } else {
      const candidates = [
        'C:\\Program Files\\Git\\usr\\bin\\openssl.exe',
        'C:\\Program Files\\Git\\mingw64\\bin\\openssl.exe',
        'C:\\Program Files (x86)\\Git\\usr\\bin\\openssl.exe',
      ];
      for (const exe of candidates) {
        if (!existsSync(exe)) continue;
        execFileSync(exe, args, { stdio: 'pipe', timeout: 20000, env });
        opensslDone = true;
        break;
      }
    }
    if (!opensslDone) throw new Error('openssl 可执行文件未找到');
    ctx.state.tlsCertPem = readFileSync(cPem);
    ctx.state.tlsKeyPem = readFileSync(kPem);
  } catch (e) {
    console.log('openssl 不可用，TLS wire 部分将跳过:', String(e.message).slice(0, 80));
  }

  ctx.admin = new Api();
  const ar = await ctx.admin.login(CFG.adminUser, CFG.adminPass);
  if (ar.status !== 200 || ar.body?.code !== "OK") throw new Error(`admin 登录失败: HTTP ${ar.status}`);
  ctx.note(`admin 登录成功`);

  ctx.user = new Api();
  const uname = 'nv_' + rand();
  const ur = await ensureUser(ctx.admin, uname, 'Passw0rd!123', 'NV 验证用户');
  if (ur.status !== 200 || ur.body?.code !== "OK") throw new Error(`测试用户注册失败: HTTP ${ur.status} ${JSON.stringify(ur.body)}`);
  const ws = await ctx.user.ensureWorkspace();
  ctx.note(`测试用户 ${uname}，workspace=${ws.name}(#${ws.id})`);

  // 供 WS-04/WS-06 使用的两个一次性成员
  ctx.editor = new Api();
  const eu = 'nv_ed_' + rand();
  const er = await ensureUser(ctx.admin, eu, 'Passw0rd!123', eu);
  if (er.status !== 200 || er.body?.code !== "OK") throw new Error('EDITOR 用户注册失败');
  ctx.state.editorId = er.body.data.userId;
  ctx.viewer = new Api();
  const vu = 'nv_vw_' + rand();
  const vr = await ensureUser(ctx.admin, vu, 'Passw0rd!123', vu);
  if (vr.status !== 200 || vr.body?.code !== "OK") throw new Error('VIEWER 用户注册失败');
  ctx.state.viewerId = vr.body.data.userId;
  ok(await ctx.user.raw('POST', `/api/workspaces/${ws.id}/members`, { username: eu, role: 'EDITOR' }), '预置 EDITOR');
  ok(await ctx.user.raw('POST', `/api/workspaces/${ws.id}/members`, { username: vu, role: 'VIEWER' }), '预置 VIEWER');
}

async function cleanup() {
  const lines = [];
  for (const id of ctx.servers) {
    try { await ctx.user.raw('POST', `/api/servers/${id}/stop`); } catch { /* 尽力而为 */ }
    try {
      const r = await ctx.user.raw('DELETE', `/api/servers/${id}`);
      lines.push(`清理 server #${id}: HTTP ${r.status}`);
    } catch (e) { lines.push(`清理 server #${id} 失败: ${e.message}`); }
  }
  for (const { api, id } of ctx.otherServers) {
    try { await api.raw('POST', `/api/servers/${id}/stop`); } catch { /* 尽力而为 */ }
    try {
      const r = await api.raw('DELETE', `/api/servers/${id}`);
      lines.push(`清理 server #${id}（其他用户）: HTTP ${r.status}`);
    } catch (e) { lines.push(`清理 server #${id} 失败: ${e.message}`); }
  }
  if (ctx.state.extraWs != null) {
    try {
      const r = await ctx.user.raw('DELETE', `/api/workspaces/${ctx.state.extraWs}`);
      lines.push(`清理 workspace #${ctx.state.extraWs}: HTTP ${r.status}`);
    } catch { lines.push(`清理 workspace #${ctx.state.extraWs} 失败（可能有残留资源）`); }
  }
  return lines;
}

function fmtMs(ms) { return ms >= 1000 ? (ms / 1000).toFixed(1) + 's' : ms + 'ms'; }

async function main() {
  console.log(`== MockX 原生验证 ==\nAPI: ${CFG.apiBase}`);
  const healthy = await waitForApi();
  if (!healthy) throw new Error('后端可达但 admin 登录失败，请检查种子账号');
  console.log('后端就绪，开始 setup…');
  await setup();
  console.log(`setup 完成（ctx.user=${ctx.user.username}）\n`);

  for (const g of groups) {
    console.log(`\n── ${g.domain} ──`);
    for (const c of g.cases) {
      currentNotes = [];
      const t0 = Date.now();
      let status;
      let detail = '';
      try {
        await c.fn(ctx);
        status = '✅';
      } catch (e) {
        if (e.skip) { status = '⏭'; detail = e.message; }
        else { status = '❌'; detail = e.message; }
      }
      const ms = Date.now() - t0;
      results.push({ id: c.id, title: c.title, status, ms, detail, notes: [...currentNotes] });
      console.log(`${status} ${c.id} ${c.title} (${fmtMs(ms)})${detail ? '\n   └ ' + detail : ''}${currentNotes.length ? '\n   ℹ ' + currentNotes.join('；') : ''}`);
    }
  }

  const cleanLines = await cleanup();

  const pass = results.filter((r) => r.status === '✅').length;
  const fail = results.filter((r) => r.status === '❌').length;
  const skip = results.filter((r) => r.status === '⏭').length;

  // ── 生成报告 ──
  const now = new Date();
  const md = [];
  md.push(`# MockX 原生验证报告`);
  md.push('');
  md.push(`- 时间：${now.toISOString()}（本地）`);
  md.push(`- 后端：${CFG.apiBase}｜前端：${CFG.webBase}`);
  md.push(`- 结果：**✅ ${pass} 通过｜❌ ${fail} 失败｜⏭ ${skip} 跳过**（共 ${results.length} 项）`);
  if (filters.length) md.push(`- 过滤：只跑了 ${filters.join(', ')}`);
  md.push('');
  for (const g of groups) {
    const rs = results.filter((r) => g.cases.some((c) => c.id === r.id));
    if (!rs.length) continue;
    md.push(`## ${g.domain}`);
    md.push('');
    md.push('| ID | 用例 | 状态 | 耗时 | 备注 |');
    md.push('|----|------|------|------|------|');
    for (const r of rs) {
      const noteParts = [];
      if (r.detail) noteParts.push(r.detail);
      if (r.notes.length) noteParts.push(...r.notes);
      md.push(`| ${r.id} | ${r.title} | ${r.status} | ${fmtMs(r.ms)} | ${noteParts.join('；').replaceAll('|', '\\|')} |`);
    }
    md.push('');
  }
  if (cleanLines.length) {
    md.push(`## 清理记录`);
    md.push('');
    for (const l of cleanLines) md.push(`- ${l}`);
  }

  const dir = dirname(fileURLToPath(import.meta.url));
  writeFileSync(join(dir, 'REPORT.md'), md.join('\n'), 'utf8');
  writeFileSync(join(dir, 'results.json'), JSON.stringify({ time: now.toISOString(), pass, fail, skip, results }, null, 2), 'utf8');

  console.log(`\n== 汇总：✅ ${pass} ｜ ❌ ${fail} ｜ ⏭ ${skip} ==`);
  console.log('报告：e2e/native_verify/REPORT.md');
  process.exitCode = fail > 0 ? 1 : 0;
}

main().catch((e) => {
  console.error('runner 异常终止:', e.message);
  process.exitCode = 2;
});
