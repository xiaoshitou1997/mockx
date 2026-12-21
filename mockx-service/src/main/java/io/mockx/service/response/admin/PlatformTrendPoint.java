package io.mockx.service.response.admin;

/** 平台趋势单点（按日聚合）：date=YYYY-MM-DD；registrations=当日注册数；requests=当日请求量；
 * hits=命中数（MATCHED）；missesAndErrors=未命中与失败数（ENDPOINT_MISS/SCENE_MISS/ERROR，与业务面仪表盘同口径）。 */
public record PlatformTrendPoint(String date, long registrations, long requests, long hits, long missesAndErrors) {
}
