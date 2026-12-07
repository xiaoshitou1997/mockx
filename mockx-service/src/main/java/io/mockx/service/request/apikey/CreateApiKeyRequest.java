package io.mockx.service.request.apikey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "创建 API Key 请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateApiKeyRequest {

    @Schema(description = "API Key 名称，选填，最长 64 字符，留空时使用默认名称")
    @Size(max = 64, message = "{validation.apiKey.name.size}")
    private String name;
}
