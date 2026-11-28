package io.mockx.dto.apikey;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 创建 API Key 请求：name 缺省时服务端用 "default"。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateApiKeyRequest {

    @Size(max = 64, message = "{validation.apiKey.name.size}")
    private String name;
}
