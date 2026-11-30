package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "分页查询服务下对话列表请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListServerConversationsRequest {
    @Schema(description = "页码，从 1 开始，默认 1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private long page = 1;
    @Schema(description = "每页条数，默认 10，上限 100")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = 100, message = "{validation.page.size.max}")
    private long size = 10;
}
