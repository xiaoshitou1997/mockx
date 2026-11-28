package io.mockx.dto.apikey;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 新建 API Key 的响应载体。
 *
 * <p>{@code message} 是系统生成文案，由服务端按请求 locale 渲染后下发
 * （spring-guide「国际化」生成方判据：系统生成的描述性文案由后端输出译文，前端原样展示）。</p>
 */
@Data
@AllArgsConstructor
public class ApiKeyCreatedView {
    private Long id;
    private String name;
    private String key;
    private String message;
}
