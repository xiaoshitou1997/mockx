package io.mockx.service.response.diameter;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "Diameter AVP 字典定义项")
@Data
@AllArgsConstructor
public class AvpDefinitionResponse {

    @Schema(description = "AVP 名称")
    private String name;

    @Schema(description = "AVP Code，取值 0-4294967295")
    private int code;

    @Schema(description = "AVP 数据类型，取值 UNSIGNED32/UNSIGNED64/INTEGER32/ENUMERATED/TIME/UTF8STRING/IDENTITY/ADDRESS/OCTETSTRING/GROUPED")
    private String type;

    @Schema(description = "厂商 ID，0 表示标准（无厂商）AVP")
    private long vendorId;
}
