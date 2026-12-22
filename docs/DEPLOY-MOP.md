# MockX 部署 MOP（腾讯云/通用 Docker 主机）

> 面向运维的部署与升级手册。部署形态：Docker Compose 单机（postgres+redis+rustfs+service+web 五容器）。
> 交付物：`mockx-images.tar.gz`（service+web 两镜像）+ `docker-compose.yaml` + `.env`。

## 0. 机器要求

- 2C4G 起（推广试水）/ 4C8G（稳定运行）；Docker 24+ 与 Compose v2；开放端口：9890（Web 入口）、9878（直连 API，可选）
- Mock 引擎端口：服务建在哪个端口就需要哪个端口可达（公网联调需在安全组放行对应端口段 TCP+UDP，或约定端口段统一放行）。RADIUS/SNMP/COAP 走 UDP——compose 端口段必须同时声明 /udp 映射，缺 UDP 时三协议包到不了引擎全部超时（2026-12-21 实证）

## 1. 首次部署

```bash
# 1. 上传部署包并解压
mkdir -p ~/mockx && cd ~/mockx
# （上传 mockx-images.tar.gz、docker-compose.yaml、.env 到此目录）

# 2. 载入镜像
docker load -i mockx-images.tar.gz

# 3. 生成必需密钥（首次）
echo "POSTGRES_PASSWORD=$(openssl rand -hex 16)" >> .env
echo "REDIS_PASSWORD=$(openssl rand -hex 16)" >> .env
echo "MOCKX_JWT_SECRET=$(openssl rand -hex 32)" >> .env
# 引导管理员凭据（首登后请立即修改）
echo "MOCKX_ADMIN_USERNAME=admin" >> .env
echo "MOCKX_ADMIN_PASSWORD=<强密码>" >> .env

# 4. 可选项
# LLM（generate_mock/委托形态需要；不配则细粒度工具不受影响）
echo "SPRING_AI_OPENAI_BASE_URL=<团队网关>/v1" >> .env
echo "SPRING_AI_OPENAI_API_KEY=<网关Key>" >> .env
echo "SPRING_AI_OPENAI_CHAT_MODEL=<模型名>" >> .env
# HTTPS 部署置 true（HTTP 直连保持缺省 false，否则非 localhost 登录态失效）
# echo "MOCKX_APP_SESSION_COOKIE_SECURE=true" >> .env

# 5. 起栈
docker compose up -d
# service 健康（约 30s）：docker compose ps
```

## 2. 验证清单

```bash
# 容器全 healthy
docker compose ps
# Web 可访问
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:9890/
# 注册开关（默认开）：浏览器打开 http://<IP>:9890 → 注册一个账号 → 能进工作区
# 引导管理员登录：admin / <MOCKX_ADMIN_PASSWORD>
```

## 3. 升级流程（新版本镜像）

```bash
cd ~/mockx
docker load -i mockx-images.tar.gz
sed -i 's/^MOCKX_TAG=.*/MOCKX_TAG=<新tag>/; s/^MOCKX_WEB_TAG=.*/MOCKX_WEB_TAG=<新tag>/' .env
docker compose up -d
# 引擎监听随容器重启：DB 状态 RUNNING 的服务由启动恢复逻辑自动拉起；若个别未恢复，重新「启动」即可
```

## 4. HTTPS 切换（拿到域名+证书后）

1. 证书放 `~/mockx/certs/`（fullchain.pem / privkey.pem）
2. compose 的 web 服务挂证书目录并切换 nginx 配置为 TLS 监听（443）
3. `.env` 加 `MOCKX_APP_SESSION_COOKIE_SECURE=true` 后 `docker compose up -d`
4. 安全组/防火墙放行 443，收窄 9890

## 5. 已知运行语义（值班须知）

- 引擎监听随容器生命周期：**容器重启后 DB 状态 RUNNING 的服务由启动恢复逻辑自动拉起**；个别未恢复的重新「启动」即可
- 请求日志保留 168 小时（7 天）自动清理
- 服务状态诊断条（CONFIGURED_RUNNING_RUNTIME_STOPPED 等）在服务器详情页可见，按提示处理
- 快照协议（COAP/SNMP）配置变更需重启服务生效
- 管理台设置页两个全局开关：自助注册开关、MCP 工具形态（fine_grained/delegate）——实时生效
