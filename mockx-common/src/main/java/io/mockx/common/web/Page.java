package io.mockx.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "分页结果载体：rows 为当前页数据，total 为符合条件的总记录数")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Page<T> {

    @Schema(description = "当前页数据列表")
    private List<T> rows;
    @Schema(description = "总记录数", example = "42")
    private long total;
}
