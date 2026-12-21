package io.mockx.service.response.admin;

import java.util.List;

/** 平台趋势响应（M3 管理台仪表盘丰富化 2026-12-21）：近 N 天逐日注册/请求/命中聚合，日期连续（空缺日补零）。 */
public record GetPlatformTrendResp(List<PlatformTrendPoint> points) {
}
