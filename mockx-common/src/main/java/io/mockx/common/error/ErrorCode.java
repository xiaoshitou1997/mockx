package io.mockx.common.error;

import org.springframework.http.HttpStatus;

/**
 * 错误码契约：{@code ServiceException}、全局异常处理器与文案解析共同依赖的唯一类型。
 *
 * <p>{@link #code()} 是字符串契约标识，等于枚举常量名，全集唯一（由单元测试扫描全部错误码枚举校验）；
 * {@link #messageKey()} 不作为存储字段，按固定规则派生：{@code error. + code}，
 * 文案键在 {@code messages*.properties} 双语同批补齐。</p>
 */
public interface ErrorCode {

    /** HTTP 状态一律用标准 {@link HttpStatus} 枚举常量承载，不以 int/String 承载。 */
    HttpStatus status();

    /** 字符串契约标识，等于枚举常量名，全集唯一。 */
    String code();

    /** 文案键派生规则一处实现：{@code error.<code>}，各枚举不存文案键。 */
    default String messageKey() {
        return "error." + code();
    }
}
