# 安全策略

## 报告漏洞

请**不要**通过公开 Issue 报告安全漏洞。请使用 GitHub 仓库的 Security Advisories（"Report a vulnerability"）私下提交，或联系维护者提供私下渠道。

报告请包含：

- 受影响的版本或提交
- 复现步骤与最小化请求/配置
- 影响评估（例如未授权访问、跨工作区数据泄露、远程代码执行）
- 已知的缓解措施

维护者会在确认后尽快回复，并在修复发布后致谢（如报告者同意）。

## 支持范围

| 版本 | 安全修复 |
|------|----------|
| 1.2.x | 支持 |
| < 1.2 | 不保证 |

## 部署注意事项

- 首次部署必须修改默认管理员凭据（`MOCKX_ADMIN_PASSWORD_HASH`，BCrypt 哈希注入）与 `MOCKX_JWT_SECRET`；本地播种的 e2e 账号（`MOCKX_E2E_PASSWORD`）仅限联调环境
- 本地注册通道已移除（`POST /api/auth/register` 已下线）：多用户认证只走 OIDC 联邦登录，本地登录仅面向 env 播种的初始管理员与 e2e 账号
- `GET /api/health` 是公开存活探测接口，仅返回 `status`，不探测数据库等外部依赖
- 生产环境不要使用 `MOCKX_CORS_ALLOWED_ORIGINS=*`，应配置明确的来源
- 容器化部署默认不播种测试账号（`MOCKX_E2E_ENABLED=false`）；本地联调按需开启
- Mock Server 会监听用户配置的端口；仅在有边界控制的网络中暴露这些端口
- 脚本响应模式（SCRIPT）会执行用户提供的 JavaScript，请仅向可信用户授予相应权限
- LLM/OSS/数据库凭据通过环境变量注入，不要写入仓库或镜像
