package io.mockx.service.request.apikey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "创建 API Key 请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateApiKeyReq {

    @Schema(description = "API Key 名称，必填，1-64 字符")
    @NotBlank(message = "{validation.apiKey.name.blank}")
    @Size(max = 64, message = "{validation.apiKey.name.size}")
    private String name;
}
