## 变更说明

<!-- 改了什么、为什么改 -->

## 行为影响

<!-- 接口契约 / 状态机 / 匹配与权限语义是否变化；若变化，附 PRD/HLD 修订说明 -->

## 验证

- [ ] `cd mockx-service && mvn test`
- [ ] `python -m pytest e2e/mockx_full_suite/api -q`
- [ ] UI 改动：`python -m pytest e2e/mockx_full_suite/ui/test_ui_consistency.py -q` + 相关页面套件
- [ ] 行为变更已同步 `docs/PRD.md` / `docs/HLD.md`
- [ ] 未提交真实凭据、构建产物或测试截图

## 附注

<!-- 明暗双模式截图、迁移说明、已知限制等 -->
