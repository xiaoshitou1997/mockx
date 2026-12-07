package io.mockx.service.request.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "克隆 Server 请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CloneServerRequest {
    @Schema(description = "克隆体名称，选填，留空时自动生成副本名称，最长 128 字符")
    @Size(max = 128, message = "{validation.server.clone.name.size}")
    private String name;
}
