package io.mockx.dto.diameter;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 注册 Diameter AVP 定义请求：type 取值域（AvpType 枚举）在 Service 校验。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterAvpRequest {

    @NotBlank
    private String name;

    /** AVP Code 为 32 位无符号整数。 */
    @NotNull
    @Min(0)
    @Max(4294967295L)
    private Integer code;

    @NotBlank
    private String type;

    @Min(0)
    private Long vendorId;
}
