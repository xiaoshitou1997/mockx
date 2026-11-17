// MockX 原生验证公共库：HTTP 客户端 / 断言助手 / 轮询 / wire 探针（Node >= 18，零第三方依赖）
import net from 'node:net';
import http from 'node:http';
import https from 'node:https';

export const CFG = {
  apiBase: process.env.MOCKX_API_BASE || 'http://127.0.0.1:9878',
  webBase: process.env.MOCKX_WEB || 'http://127.0.0.1:9879',
  adminUser: process.env.MOCKX_ADMIN_USERNAME || 'admin',
  adminPass: process.env.MOCKX_ADMIN_PASSWORD || 'changeme123',
  serverPrefix: 'NV-',
  wsPrefix: 'NV-默认',
  portMin: 18300,
  portMax: 18499,
};

export class Skip extends Error {
  constructor(reason) { super(reason); this.skip = true; }
}

/** 管理面 API 客户端：自动携带 Bearer token 与 X-Workspace-Id，响应统一 {status, body} */
export class Api {
  constructor(base = CFG.apiBase) {
    this.base = base;
    this.token = null;
    this.workspaceId = null;
    this.username = null;
    this.password = null;
  }

  async raw(method, path, body, opts = {}) {
    const headers = { ...(opts.headers || {}) };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (this.token && !opts.noAuth) headers['Authorization'] = `Bearer ${this.token}`;
    if (this.workspaceId && !opts.noWorkspace) headers['X-Workspace-Id'] = String(this.workspaceId);
    const res = await fetch(this.base + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(opts.timeout || 30000),
    });
    const text = await res.text();
    let json = null;
    if (text) { try { json = JSON.parse(text); } catch { json = { raw: text }; } }
    return { status: res.status, body: json, text };
  }

  async login(username, password) {
    const r = await this.raw('POST', '/api/auth/login', { username, password }, { noAuth: true, noWorkspace: true });
    if (r.status === 200 && r.body?.code === 0) {
      this.token = r.body.data.token;
      this.username = username;
      this.password = password;
    }
    return r;
  }

  async register(username, password, name) {
    const r = await this.raw('POST', '/api/auth/register', { username, password, name }, { noAuth: true, noWorkspace: true });
    if (r.status === 200 && r.body?.code === 0) {
      this.token = r.body.data.token;
      this.username = username;
      this.password = password;
    }
    return r;
  }

  /** 取第一个名为 prefix 开头的 workspace，没有则创建 */
  async ensureWorkspace(name = CFG.wsPrefix) {
    const list = await this.raw('GET', '/api/workspaces');
    const rows = asRows(list.body?.data);
    const found = rows.find((w) => w.name === name);
    if (found) { this.workspaceId = found.id; return found; }
    const r = await this.raw('POST', '/api/workspaces', { name });
    if (r.status !== 200 || r.body?.code !== 0) {
      throw new Error(`ensureWorkspace 失败: HTTP ${r.status} ${JSON.stringify(r.body)}`);
    }
    this.workspaceId = r.body.data.id;
    return r.body.data;
  }
}

/** data 可能是数组或 {records: []}，统一成数组 */
export function asRows(data) {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.records)) return data.records;
  return [];
}

/** 断言管理面成功（HTTP 200 + code=0），返回 data */
export function ok(r, what = '') {
  if (r.status !== 200 || r.body?.code !== 0) {
    throw new Error(`期望成功${what ? '（' + what + '）' : ''}: HTTP ${r.status} code=${r.body?.code} msg=${r.body?.message}`);
  }
  return r.body?.data;
}

/** 断言失败响应的 HTTP 状态（可选业务码），返回业务码便于记录 */
export function rejected(r, httpStatus, bizCode, what = '') {
  const ctx = `期望被拒${what ? '（' + what + '）' : ''}: 实际 HTTP ${r.status} code=${r.body?.code} msg=${r.body?.message}`;
  if (r.status !== httpStatus) throw new Error(ctx);
  if (bizCode !== undefined && r.body?.code !== bizCode) throw new Error(ctx);
  return r.body?.code;
}

export async function until(fn, { timeout = 20000, step = 500, desc = '条件' } = {}) {
  const t0 = Date.now();
  for (;;) {
    const v = await fn();
    if (v) return v;
    if (Date.now() - t0 > timeout) throw new Error(`轮询超时（${timeout}ms）：${desc}`);
    await sleep(step);
  }
}

export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

export function rand(n = 8) {
  let s = '';
  while (s.length < n) s += Math.floor(Math.random() * 36).toString(36);
  return s;
}

/** 在 18300-18499 里挑一个本机空闲端口 */
export function pickPort() {
  return new Promise((resolve, reject) => {
    const attempt = (left) => {
      if (left <= 0) return reject(new Error('无可用端口'));
      const port = CFG.portMin + Math.floor(Math.random() * (CFG.portMax - CFG.portMin + 1));
      const srv = net.createServer();
      srv.once('error', () => attempt(left - 1));
      srv.listen(port, '127.0.0.1', () => srv.close(() => resolve(port)));
    };
    attempt(10);
  });
}

/** wire 级 HTTP 请求（打到 mock 服务真实端口） */
export async function wire(method, port, path, { headers, body, timeout = 10000 } = {}) {
  const h = { ...(headers || {}) };
  if (body !== undefined && h['Content-Type'] === undefined) h['Content-Type'] = 'application/json';
  const res = await fetch(`http://127.0.0.1:${port}${path}`, {
    method,
    headers: h,
    body: body === undefined ? undefined : (typeof body === 'string' ? body : JSON.stringify(body)),
    signal: AbortSignal.timeout(timeout),
  });
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch { /* 非 JSON 响应体保留文本 */ }
  return { status: res.status, text, json };
}

/** HTTP 长连接复用探测：keepAlive Agent 串行 n 个请求，返回 {ok, created, statuses} */
export function wireKeepAlive(port, path, n = 20) {
  return new Promise((resolve, reject) => {
    const agent = new http.Agent({ keepAlive: true });
    let created = 0;
    agent.on('connection', () => { created += 1; });
    let done = 0;
    const statuses = [];
    const next = () => {
      if (done >= n) {
        agent.destroy();
        resolve({ ok: statuses.every((s) => s === 200), created, statuses });
        return;
      }
      const req = http.get({ host: '127.0.0.1', port, path, agent, timeout: 8000 }, (res) => {
        res.resume();
        res.on('end', () => { statuses.push(res.statusCode); done += 1; next(); });
      });
      req.on('error', reject);
      req.on('timeout', () => req.destroy(new Error('keepalive 请求超时')));
    };
    next();
  });
}

/** TLS wire 请求（自签证书，跳过校验） */
export function wireTls(port, path) {
  return new Promise((resolve, reject) => {
    const req = https.request({ host: '127.0.0.1', port, path, method: 'GET', rejectUnauthorized: false, timeout: 8000 }, (res) => {
      let text = '';
      res.on('data', (d) => { text += d; });
      res.on('end', () => {
        let json = null;
        try { json = JSON.parse(text); } catch { /* 保留文本 */ }
        resolve({ status: res.statusCode, text, json });
      });
    });
    req.on('timeout', () => req.destroy(new Error('TLS 请求超时')));
    req.on('error', reject);
    req.end();
  });
}

/** WebSocket 升级握手探针（raw HTTP Upgrade），返回 {upgraded, status} */
export function wsHandshake(port, path = '/ws') {
  return new Promise((resolve, reject) => {
    const key = Buffer.from('mockxnativeverify0', 'utf8').toString('base64');
    const req = http.request({
      host: '127.0.0.1', port, path,
      headers: { Connection: 'Upgrade', Upgrade: 'websocket', 'Sec-WebSocket-Key': key, 'Sec-WebSocket-Version': '13' },
      timeout: 8000,
    });
    req.on('upgrade', (res, socket) => { const s = res.statusCode; socket.destroy(); resolve({ upgraded: true, status: s }); });
    req.on('response', (res) => { resolve({ upgraded: false, status: res.statusCode }); });
    req.on('timeout', () => req.destroy(new Error('握手超时')));
    req.on('error', reject);
    req.end();
  });
}

/**
 * WebSocket 帧级回环：握手 → 发 masked 文本帧 → 读文本响应 → 发 Ping → 读 Pong。
 * 返回 { upgraded, textReply, pong }。
 */
export function wsRoundTrip(port, path, text) {
  return new Promise((resolve, reject) => {
    const key = Buffer.from('mockxnativeverify0', 'utf8').toString('base64');
    const req = http.request({
      host: '127.0.0.1', port, path,
      headers: { Connection: 'Upgrade', Upgrade: 'websocket', 'Sec-WebSocket-Key': key, 'Sec-WebSocket-Version': '13' },
      timeout: 8000,
    });
    const fail = (e) => { try { req.destroy(); } catch { /* ignore */ } reject(e); };
    req.on('response', (res) => resolve({ upgraded: false, status: res.statusCode, textReply: null, pong: false }));
    req.on('timeout', () => fail(new Error('握手超时')));
    req.on('error', fail);
    req.on('upgrade', (res, socket) => {
      const out = { upgraded: true, status: res.statusCode, textReply: null, pong: false };
      const timer = setTimeout(() => { socket.destroy(); reject(new Error('WS 帧超时: ' + JSON.stringify(out))); }, 8000);

      const sendClient = (opcode, payload) => {
        const mask = Buffer.from([0x11, 0x22, 0x33, 0x44]);
        const body = Buffer.from(payload, 'utf8');
        const masked = Buffer.alloc(body.length);
        for (let i = 0; i < body.length; i++) masked[i] = body[i] ^ mask[i % 4];
        const head = Buffer.from([0x80 | opcode, 0x80 | masked.length]);
        socket.write(Buffer.concat([head, mask, masked]));
      };

      let buf = Buffer.alloc(0);
      let stage = 0; // 0=等文本响应 1=等 Pong
      const readFrame = () => {
        if (buf.length < 2) return null;
        const opcode = buf[0] & 0x0f;
        let len = buf[1] & 0x7f;
        let off = 2;
        if (len === 126) { if (buf.length < 4) return null; len = buf.readUInt16BE(2); off = 4; }
        if (buf.length < off + len) return null;
        const payload = buf.slice(off, off + len);
        buf = buf.slice(off + len);
        return { opcode, payload };
      };
      socket.on('data', (d) => {
        buf = Buffer.concat([buf, d]);
        for (;;) {
          const f = readFrame();
          if (!f) break;
          if (stage === 0 && (f.opcode === 0x1 || f.opcode === 0x2)) {
            out.textReply = f.payload.toString('utf8');
            stage = 1;
            sendClient(0x9, ''); // Ping
          } else if (stage === 1 && f.opcode === 0xA) {
            out.pong = true;
            clearTimeout(timer);
            socket.destroy();
            resolve(out);
            return;
          }
          // 其他控制帧（如服务端主动 Ping）忽略，继续读
        }
      });
      socket.on('error', (e) => { clearTimeout(timer); fail(e); });
      sendClient(0x1, text);
    });
    req.end();
  });
}
