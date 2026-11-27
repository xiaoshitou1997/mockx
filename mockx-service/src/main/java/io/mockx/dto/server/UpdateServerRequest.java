package io.mockx.dto.server;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateServerRequest {
    @NotBlank(message = "名称不能为空")
    private String name;
    private String description;
    private ServerEnvironment environment;
    private List<String> tags;
    private Protocol protocol;
    private String host;
    @Min(value = 1, message = "端口范围 1-65535")
    @Max(value = 65535, message = "端口范围 1-65535")
    private Integer port;
    private Boolean tlsEnabled;
    private String certPem;
    private String keyPem;
}
