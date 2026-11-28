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

    @NotBlank(message = "{validation.avp.name.notBlank}")
    private String name;

    /** AVP Code 为 32 位无符号整数。 */
    @NotNull(message = "{validation.avp.code.notNull}")
    @Min(value = 0, message = "{validation.avp.code.min}")
    @Max(value = 4294967295L, message = "{validation.avp.code.max}")
    private Integer code;

    @NotBlank(message = "{validation.avp.type.notBlank}")
    private String type;

    @Min(value = 0, message = "{validation.avp.vendorId.min}")
    private Long vendorId;
}
