package io.mockx.dto.template;

import lombok.Data;

import java.util.List;

@Data
public class PanelTemplate {
    private String title;
    private String type;
    private String cachePrefix;
    private List<PanelColumn> columns;
}
