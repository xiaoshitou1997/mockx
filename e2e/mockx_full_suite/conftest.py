# -*- coding: utf-8 -*-
"""MockX 全量测试套件 - 共享 fixtures。

前置条件：后端 (9878) 与前端 (9879) 已启动；管理员账号可用（测试用户由管理员经系统建号功能幂等创建）。
运行：python -m pytest e2e/mockx_full_suite -v
可覆盖：MOCKX_API_BASE / MOCKX_WEB / MOCKX_E2E_USERNAME / MOCKX_E2E_PASSWORD /
        MOCKX_ADMIN_USERNAME / MOCKX_ADMIN_PASSWORD / MOCKX_E2E_HEADLESS
"""
import json
import os
import re

import pytest
import requests

API_BASE = os.environ.get("MOCKX_API_BASE", "http://127.0.0.1:9878").rstrip("/")
WEB = os.environ.get("MOCKX_WEB", "http://127.0.0.1:9879").rstrip("/")
# Mock 运行时端口可达主机：被测栈部署在容器/远端时经 MOCKX_WIRE_HOST 指向宿主可达地址
WIRE_HOST = os.environ.get("MOCKX_WIRE_HOST", "127.0.0.1")
E2E_USER = os.environ.get("MOCKX_E2E_USERNAME", "e2e")
E2E_PASS = os.environ.get("MOCKX_E2E_PASSWORD", "changeme123")
ADMIN_USER = os.environ.get("MOCKX_ADMIN_USERNAME", "admin")
ADMIN_PASS = os.environ.get("MOCKX_ADMIN_PASSWORD", "changeme123")
TIMEOUT = float(os.environ.get("MOCKX_TEST_TIMEOUT", "20"))
HEADLESS = os.environ.get("MOCKX_E2E_HEADLESS", "1") != "0"

# 管理员建号的统一初始密码约定（多用户隔离用例均以此口令建号，便于按名登录）
USER_PASS = "Passw0rd!"

# 协议服务器端口池：测试内自行动态分配，避免互相冲突；部署侧 compose 端口映射是预声明的
# （Docker 不能动态追加映射），映射窗口小于默认池时以 MOCKX_PORT_RANGE=18100-18119 对齐
# （48 测试机 20 端口位裁决，2026-12-22）
PORT_RANGE = tuple(int(x) for x in os.environ.get("MOCKX_PORT_RANGE", "18100-18599").split("-"))


def ensure_user(admin_api, username, password=USER_PASS, name=None):
    """管理员经系统建号功能创建用户（幂等）：用户名已存在（USERNAME_EXISTS）时跳过。
    R1' 合表：建号固定业务用户（USER），角色分配随 RBAC 退役删除。"""
    body = {"username": username, "password": password}
    if name:
        body["name"] = name
    r = admin_api.req("POST", "/admin-api/users", json=body)
    if r.status_code == 200 and r.json().get("code") == 100000:
        return
    body_json = r.json() if r.content else {}
    assert body_json.get("code") == 109002, \
        f"ensure_user {username} failed: http={r.status_code} body={r.text[:200]}"


def e2e_token_for(username, password=USER_PASS):
    """多用户隔离用例的令牌：管理员建号时已设初始密码，直接走正常口令登录签发会话令牌。"""
    r = requests.post(f"{API_BASE}/api/auth/login",
                      json={"username": username, "password": password}, timeout=30)
    assert r.status_code == 200 and r.json()["code"] == 100000, \
        f"login as {username} failed: {r.text[:200]}"
    return r.json()["data"]["token"]

MOCK_PROTOCOLS = ["HTTP", "WEBSOCKET", "COAP", "SNMP", "DIAMETER", "SMPP"]

# 单对象响应载体解包表（规范：出参一律 ${Action}${Entity}Response 并以字段承载）：
# (URL 正则, 请求方法, 承载字段)。命中时把包络 data 还原为内层实体视图，
# 使存量用例断言无需逐处改写；未命中或字段缺失时原样返回。
CARRIER_FIELDS = [
    (r"/api/servers/?(\?.*)?$", "POST", "server"),
    (r"/api/servers/\d+$", "GET", "server"),
    (r"/api/servers/\d+$", "PUT", "server"),
    (r"/api/servers/import$", "POST", "server"),
    (r"/api/servers/\d+/clone$", "POST", "server"),
    (r"/admin-api/users/?(\?.*)?$", "POST", "user"),
    (r"/admin-api/users/\d+$", "PUT", "user"),
    (r"/admin-api/users/\d+/(enable|disable)$", "PUT", "user"),
    (r"/api/servers/\d+/endpoints$", "POST", "endpoint"),
    (r"/api/endpoints/\d+$", "GET", "endpoint"),
    (r"/api/endpoints/\d+$", "PUT", "endpoint"),
    (r"/api/endpoints/\d+/scenes$", "POST", "scene"),
    (r"/api/scenes/\d+$", "GET", "scene"),
    (r"/api/scenes/\d+$", "PUT", "scene"),
    (r"/api/(servers|endpoints)/\d+/conversations$", "POST", "conversation"),
    (r"/api/conversations/\d+$", "GET", "conversation"),
    (r"/api/conversations/\d+$", "PUT", "conversation"),
    (r"/api/conversations/\d+/(archive|restore)$", "POST", "conversation"),
    (r"/api/conversations/\d+/messages$", "POST", "message"),
    (r"/api/conversations/\d+/mock-plans/\d+/execute$", "POST", "message"),
    (r"/api/servers/\d+/attachments$", "POST", "attachment"),
    (r"/api/servers/\d+/attachments/upload$", "POST", "attachment"),
    (r"/api/workspaces/?(\?.*)?$", "POST", "workspace"),
    (r"/api/workspaces/\d+$", "PUT", "workspace"),
    (r"/api/request-logs/\d+$", "GET", "requestLog"),
    (r"/api/servers/\d+/requests/\d+$", "GET", "requestLog"),
    (r"/api/diameter/dictionary$", "GET", "definitions"),
    (r"/api/scripts/languages$", "GET", "languages"),
    (r"/api/templates/\d+/export$", "GET", "template"),
]


def unwrap_carrier(response, data):
    """按载体解包表还原内层实体视图。"""
    if not isinstance(data, dict):
        return data
    method = getattr(getattr(response, "request", None), "method", None)
    url = getattr(response, "url", "")
    for pattern, m, field in CARRIER_FIELDS:
        if method == m and re.search(pattern, url) and field in data:
            return data[field]
    return data


def data_of(response):
    """裸 requests 调用的包络取值：resp.json()["data"] + 载体解包。
    非 2xx 一律显式失败：全局异常处理器会把 404 包成 data=null 的 Result 信封，
    不看状态码会把「调了不存在的端点」静默吞成 None/空列表（2026-12-19 plan_flow 教训）。"""
    assert 200 <= response.status_code < 300, (
        f"{response.request.method} {response.url} -> HTTP {response.status_code}: "
        f"{response.text[:200]}"
    )
    return unwrap_carrier(response, response.json()["data"])


class Api:
    """薄 API 客户端：自动携带 token 与 X-Workspace-Id。"""

    def __init__(self, token=None, workspace_id=None):
        self.token = token
        self.workspace_id = workspace_id
        self.s = requests.Session()

    # ---- 基础 ----
    def _headers(self):
        h = {"Content-Type": "application/json"}
        if self.token:
            h["Authorization"] = f"Bearer {self.token}"
        if self.workspace_id:
            h["X-Workspace-Id"] = str(self.workspace_id)
        return h

    def req(self, method, path, token=None, workspace=None, **kw):
        """workspace=None 用默认；workspace=False 强制省略 X-Workspace-Id。
        files= 走 multipart（自动 Content-Type）；timeout 可覆盖（LLM 长调用）。"""
        headers = self._headers()
        if token:
            headers["Authorization"] = f"Bearer {token}"
        if workspace is False:
            headers.pop("X-Workspace-Id", None)
        elif isinstance(workspace, int):
            headers["X-Workspace-Id"] = str(workspace)
        if kw.get("files") is not None:
            headers.pop("Content-Type", None)  # 让 requests 自动生成 multipart 边界
        timeout = kw.pop("timeout", TIMEOUT)
        r = self.s.request(method, f"{API_BASE}{path}", headers=headers, timeout=timeout, **kw)
        self.last = r
        return r

    # ---- 认证 ----
    def login(self, username, password):
        r = self.req("POST", "/api/auth/login", json={"username": username, "password": password})
        assert r.status_code == 200 and r.json()["code"] == 100000, f"login failed: {r.text[:200]}"
        data = r.json()["data"]
        self.token = data["token"]
        # 自动解析默认工作区（多数接口要求 X-Workspace-Id）；
        # 空库（首次启动或 SPRING_JPA_HIBERNATE_DDL_AUTO=create-drop）→ 自动补建一个
        self.workspace_id = None
        try:
            wr = self.req("GET", "/api/workspaces")
            wdata = wr.json().get("data", {}).get("items") or []
            if wdata:
                self.workspace_id = wdata[0]["id"]
            else:
                cr = self.req("POST", "/api/workspaces", json={"name": "E2E-默认"})
                if cr.status_code == 200 and cr.json().get("code") == 100000:
                    created = cr.json()["data"]
                    self.workspace_id = created["id"] if isinstance(created, dict) else created
        except Exception:
            pass
        return data

    # ---- 断言辅助 ----
    # 统一包络成功码是字符串 "0"（common/web/Result.java SUCCESS_CODE，规范基线包络），
    # 成功 message 固定 "OK"；失败 code 为错误码枚举常量名。
    SUCCESS_CODE = 100000

    def ok(self, r, msg=""):
        body = r.json() if r.content else {}
        assert r.status_code == 200, f"{msg} http={r.status_code} body={r.text[:300]}"
        assert body.get("code") == self.SUCCESS_CODE, f"{msg} code={body.get('code')} msg={body.get('message')}"
        data = unwrap_carrier(r, body.get("data"))
        # 批 4 载体翻案后创建类接口只回执 {"id":N}：对存在单查端点的资源跟进 GET 还原实体视图
        if (getattr(getattr(r, "request", None), "method", None) == "POST"
                and isinstance(data, dict) and set(data.keys()) == {"id"}):
            resolved = self._resolve_created(data["id"])
            if resolved is not None:
                return resolved
        return data

    # 创建路径 → 单查路径（仅覆盖存在 GET /{id} 的资源；users/workspaces/messages 无单查端点不还原）
    _CREATE_TO_GET = [
        (r"^/api/servers/?$", "/api/servers/{id}"),
        (r"^/api/servers/\d+/endpoints$", "/api/endpoints/{id}"),
        (r"^/api/endpoints/\d+/scenes$", "/api/scenes/{id}"),
        (r"^/api/servers/\d+/conversations$", "/api/conversations/{id}"),
        (r"^/api/endpoints/\d+/conversations$", "/api/conversations/{id}"),
    ]

    def _resolve_created(self, new_id):
        path = re.sub(r"\?.*$", "", self.last.url).replace(API_BASE, "")
        for pattern, template in self._CREATE_TO_GET:
            if re.search(pattern, path):
                r = self.req("GET", template.format(id=new_id))
                if r.status_code != 200:
                    return None
                return unwrap_carrier(r, r.json().get("data"))
        return None

    def expect(self, r, http=200, code=None, msg=""):
        body = r.json() if r.content else {}
        assert r.status_code == http, f"{msg} http={r.status_code} != {http} body={r.text[:300]}"
        expected = self.SUCCESS_CODE if code is None else code
        assert body.get("code") == expected, f"{msg} code={body.get('code')} != {expected}"
        return body

    # ---- 资源清理 ----
    def cleanup(self, token=None):
        """删除测试产生的服务器。按名字前缀识别，避免误删用户数据。（个人模板见 cleanup_templates）"""
        token = token or self.token
        try:
            r = self.req("GET", "/api/servers", params={"pageSize": 100}, token=token)
            data = r.json().get("data") or {}
            items = data.get("items") if isinstance(data, dict) else data
            for sv in items or []:
                name = sv.get("name") or ""
                if name.startswith("E2E-"):
                    if sv.get("status") in ("RUNNING", "STARTING"):
                        try:
                            self.req("POST", f"/api/servers/{sv['id']}/stop", token=token)
                        except Exception:
                            pass
                    try:
                        self.req("DELETE", f"/api/servers/{sv['id']}", token=token)
                    except Exception:
                        pass
        except Exception:
            pass

    def cleanup_templates(self, token=None):
        """删除测试产生的个人模板。只在会话首尾调用——模块级 fixture 建的模板要跨用例存活，
        不能进每个用例前后都跑的 cleanup()；这里兜住用例中断或 fixture 清理失效留下的残留，
        不让它堆进后续页面与像素基线。按名字前缀识别，且只列得到自己的，避免误删用户数据。"""
        token = token or self.token
        try:
            r = self.req("GET", "/api/templates", params={"scope": "USER", "pageSize": 100}, token=token)
            data = r.json().get("data") or {}
            items = data.get("items") if isinstance(data, dict) else data
            for tpl in items or []:
                if (tpl.get("name") or "").startswith("E2E-"):
                    try:
                        self.req("DELETE", f"/api/templates/{tpl['id']}", token=token)
                    except Exception:
                        pass
        except Exception:
            pass


def port_listening(port):
    """跨平台端口占用探测：优先 netstat -ano（Windows）；
    netstat 不可用（WSL/Linux 跑测试）时退回 socket 连接探测。"""
    import subprocess
    import socket
    try:
        # 中文 Windows 的 netstat 输出是 GBK；解析只依赖 ASCII 端口模式，replace 防解码崩线程
        out = subprocess.run(["netstat", "-ano"], capture_output=True, text=True,
                             encoding="utf-8", errors="replace", timeout=10).stdout
        return f":{port} " in out
    except Exception:
        pass
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(2)
        return s.connect_ex(("127.0.0.1", port)) == 0


def alloc_port(used):
    """在端口池中顺序分配未占用端口：查会话已用 + **DB 实时占用**
    （后端对 DB 中已存在端口一律 409，含 STOPPED；session 级快照不够）。
    本地栈（WIRE_HOST=127.0.0.1）额外查 OS 监听与本地 bind；远端栈（容器/WSL，
    发布段端口在宿主常驻监听）本地探测无意义——netstat 会把整个发布段判成占用，
    只按 DB 占用与会话已用分配，后端端口唯一性由 DB 保证。"""
    db_ports = _db_used_ports()
    remote = WIRE_HOST not in ("127.0.0.1", "localhost")
    out = ""
    if not remote:
        import socket
        import subprocess
        try:
            # GBK 输出按 utf-8 解码会让 reader 线程崩溃、stdout 变 None
            out = subprocess.run(["netstat", "-ano"], capture_output=True, text=True,
                                 encoding="utf-8", errors="replace").stdout or ""
        except Exception:
            out = ""
        for p in range(PORT_RANGE[0], PORT_RANGE[1]):
            if p in used or p in db_ports or f":{p} " in out:
                continue
            with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
                s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                try:
                    s.bind(("127.0.0.1", p))
                except OSError:
                    continue
            used.add(p)
            return p
    else:
        for p in range(PORT_RANGE[0], PORT_RANGE[1]):
            if p in used or p in db_ports:
                continue
            used.add(p)
            return p
    # 全池耗尽：回收「标记已用但 DB 均已释放」的端口重试一轮
    freed = {p for p in used if p not in db_ports and (remote or f":{p} " not in out)}
    if freed:
        used -= freed
        for p in sorted(freed):
            used.add(p)
            return p
    raise RuntimeError("port pool exhausted")


def _db_connect_args():
    """测试直连 DB 的连接参数（本地 infra 可用 MOCKX_DB_HOST/MOCKX_DB_PORT/MOCKX_DB_PASSWORD 覆盖）。"""
    return dict(host=os.environ.get("MOCKX_DB_HOST", "127.0.0.1"),
                port=int(os.environ.get("MOCKX_DB_PORT", "3306")),
                user="root",
                password=os.environ.get("MOCKX_DB_PASSWORD", ""),
                database="mockx", charset="utf8mb4", connect_timeout=3)


def _db_connect():
    """直连被测库：默认 PostgreSQL（MOCKX_DB_VENDOR=mysql 切回 MySQL 仅作兼容）。"""
    if os.environ.get("MOCKX_DB_VENDOR", "postgres").lower() == "postgres":
        import psycopg2
        return psycopg2.connect(
            host=os.environ.get("MOCKX_DB_HOST", "127.0.0.1"),
            port=int(os.environ.get("MOCKX_DB_PORT", "15432")),
            user=os.environ.get("MOCKX_DB_USER", "infra"),
            password=os.environ.get("MOCKX_DB_PASSWORD", ""),
            dbname="mockx", connect_timeout=3)
    import pymysql
    return pymysql.connect(**_db_connect_args())


def _db_used_ports():
    """实时读 DB 中已占用的端口（跨工作区全量；后端端口唯一性是全局的）。

    连不上库时直接失败：端口分配拿不到 DB 占用集合就会选中后端仍在使用的端口，
    后续建 Server 全部 409「Port already in use」，把配置错误伪装成用例失败。
    """
    try:
        conn = _db_connect()
    except Exception as exc:
        vendor = os.environ.get("MOCKX_DB_VENDOR", "postgres").lower()
        host = os.environ.get("MOCKX_DB_HOST", "127.0.0.1")
        port = os.environ.get("MOCKX_DB_PORT", "15432" if vendor == "postgres" else "3306")
        raise RuntimeError(
            "无法连接被测数据库（vendor={} {}:{}）：直连库用于状态断言与端口分配，"
            "连不上会选中后端已占用端口并引发批量 409。"
            "PostgreSQL 环境请设置 MOCKX_DB_VENDOR=postgres MOCKX_DB_HOST/PORT/USER/PASSWORD。"
            .format(vendor, host, port)
        ) from exc
    try:
        with conn.cursor() as cur:
            cur.execute("SELECT port FROM servers")
            return {r[0] for r in cur.fetchall()}
    finally:
        conn.close()


# ---------------- 会话级 fixtures ----------------

@pytest.fixture(scope="session")
def api_base():
    return API_BASE


@pytest.fixture(scope="session")
def web_base():
    return WEB


@pytest.fixture(scope="session")
def e2e_api(admin_api):
    """已登录 e2e 用户的 API 客户端（账号由管理员经系统建号功能幂等创建）。"""
    ensure_user(admin_api, E2E_USER, E2E_PASS, name="E2E Test User")
    a = Api()
    a.login(E2E_USER, E2E_PASS)
    # 会话专用工作区：默认区不能取列表[0]——生命周期/治理用例可能删除或转移任意工作区，
    # 一旦删到默认区，整个会话全部写操作 403（2026-12-23 实测 41 失败的根因）。
    _cr = a.req("POST", "/api/workspaces", json={"name": f"E2E-fixture-{os.urandom(3).hex()}"})
    if _cr.status_code == 200 and _cr.json().get("code") == 100000:
        _created = _cr.json()["data"]
        a.fixture_workspace_id = _created["id"] if isinstance(_created, dict) else _created
        a.workspace_id = a.fixture_workspace_id
    a.cleanup()
    a.cleanup_templates()
    yield a
    a.cleanup()
    a.cleanup_templates()
    _fw = getattr(a, "fixture_workspace_id", None)
    if _fw:
        try:
            a.req("DELETE", f"/api/workspaces/{_fw}", workspace=False)
        except Exception:
            pass


@pytest.fixture(scope="session")
def admin_api():
    """已登录管理员（SUPER）的 API 客户端（R1' 合表：单登录单令牌，/api/auth/login 签发，
    同一令牌通业务面 /api/** 与治理面 /admin-api/**）。"""
    a = Api()
    r = a.req("POST", "/api/auth/login", json={"username": ADMIN_USER, "password": ADMIN_PASS})
    assert r.status_code == 200 and r.json()["code"] == 100000, f"admin login failed: {r.text[:200]}"
    a.token = r.json()["data"]["token"]
    yield a


@pytest.fixture(autouse=True)
def _cleanup_e2e_servers_per_case(e2e_api):
    """每用例尾清 E2E- 前缀服务器：2026-12-22 裁决发布段收窄 18100-18119（20 位）后，
    用例间不回收则 session 中段端口必耗尽（67+ error 实测）。已证实无用例依赖
    跨用例服务器存活；模板清理仍只在 session 尾（模块级 fixture 建的模板要跨用例）。"""
    yield
    try:
        e2e_api.cleanup()
    except Exception:
        pass


@pytest.fixture(scope="session")
def used_ports(e2e_api):
    """启动时把库里已占用的端口标记为已用，避免幽灵 409。"""
    used = set()
    try:
        d = e2e_api.ok(e2e_api.req("GET", "/api/servers", params={"pageSize": 200}))
        for sv in (d.get("items") or []):
            if sv.get("port"):
                used.add(sv["port"])
    except Exception:
        pass
    return used


@pytest.fixture
def free_port(used_ports):
    """用例级端口分配+回收：teardown 时从会话已用集合移除标记，端口立即可复用。
    真实占用避让由 alloc_port 的 DB 实时查询兜底（服务器未删时 p in db_ports 跳过）。
    2026-12-22 裁决把发布段收窄到 20 端口位后，不回收则 session 中段必耗尽（67 error 实测）。"""
    port = alloc_port(used_ports)
    yield port
    used_ports.discard(port)


@pytest.fixture(scope="session")
def pw():
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        yield p


@pytest.fixture
def page(pw):
    browser = pw.chromium.launch(headless=HEADLESS, args=["--no-proxy-server"])  # 被测栈为内网直连，禁走系统代理（DLP 环境代理会拒内网 IP：requests 403 / chromium refused）
    ctx = browser.new_context(viewport={"width": 1600, "height": 900}, locale="zh-CN")
    pg = ctx.new_page()
    pg.set_default_timeout(15000)
    yield pg
    ctx.close()
    browser.close()


@pytest.fixture
def ui(page, e2e_api):
    """已登录 e2e 的页面。每个测试前后清空测试服务器，保证互不污染。"""
    e2e_api.cleanup()
    login_via_ui(page, E2E_USER, E2E_PASS)
    # 2026-12-24：e2e_api 数据全在会话夹具工作区，UI 登录默认落默认区——切过去并刷新，
    # 使 API 造数与 UI 可见性同源（servers/logs 六簇失败的根因）。
    page.evaluate("wid => localStorage.setItem('mockx_workspace_id', String(wid))", e2e_api.workspace_id)
    page.reload(wait_until="networkidle")
    yield page
    e2e_api.cleanup()


def login_via_ui(page, username, password):
    """登录并等待落点：业务用户统一落业务首页 /servers（R1' 合表：管理员登录后按角色分流落 /admin，
    走 admin_login_via_ui，本函数只用于业务用户登录）。
    fill 后必须确认受控值真实进入 React state（偶发挂载未完时 fill 只改 DOM 不触发 onChange，
    提交空凭据=100005 假失败），未生效则重试。"""
    page.goto(f"{WEB}/login", wait_until="networkidle")
    page.locator("input[type=text]").first.wait_for(state="visible", timeout=10000)
    for _ in range(3):
        page.locator("input[type=text]").first.fill(username)
        pw_box = page.locator("input[type=password]").first
        pw_box.fill(password)
        if (page.locator("input[type=text]").first.input_value() == username
                and pw_box.input_value() == password):
            break
        page.wait_for_timeout(400)
    page.locator("input[type=password]").fill(password)
    page.get_by_role("button", name="登录").click()
    page.wait_for_url("**/servers**", timeout=20000)

    """R1' 同页形态：管理员经 /login 登录落业务首页（/dashboard），侧栏出现「管理」组（管理视图融在主 Shell 内）。"""
def admin_login_via_ui(page, username=None, password=None):
    """R1' 同页形态：管理员与业务用户共用 /login 登录页，成功后全员落业务首页，
    登录落 /admin/dashboard 后侧栏治理菜单可见（菜单按角色互斥；2026-12-22 管理台徽标已退役）。fill 后确认受控值真实进入 React state（同 login_via_ui 防挂载未完重试）。"""
    username = username or ADMIN_USER
    password = password or ADMIN_PASS
    page.goto(f"{WEB}/login", wait_until="networkidle")
    page.locator("input[type=text]").first.wait_for(state="visible", timeout=10000)
    for _ in range(3):
        page.locator("input[type=text]").first.fill(username)
        pw_box = page.locator("input[type=password]").first
        pw_box.fill(password)
        if (page.locator("input[type=text]").first.input_value() == username
                and pw_box.input_value() == password):
            break
        page.wait_for_timeout(400)
    page.get_by_role("button", name="登录").click()
    page.wait_for_url("**/admin/dashboard**", timeout=20000)  # 方案 A+：管理台角色落平台仪表盘
    page.get_by_text("仪表盘", exact=True).first.wait_for(state="visible", timeout=10000)


def dump_state(page, name):
    """失败时保存截图 + 存储状态，目录固定为 evidence。"""
    import datetime
    ts = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    out = os.path.join(os.path.dirname(__file__), "evidence")
    os.makedirs(out, exist_ok=True)
    path = os.path.join(out, f"{ts}-{name}.png")
    try:
        page.screenshot(path=path, full_page=True)
    except Exception:
        pass
    return path
