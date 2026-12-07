package io.mockx.common.i18n;

/**
 * 字典选项：跨服务通用 pojo；value 为枚举项 name，label 为按 locale 渲染文案
 */
public record Option(String value, String label) {
}
