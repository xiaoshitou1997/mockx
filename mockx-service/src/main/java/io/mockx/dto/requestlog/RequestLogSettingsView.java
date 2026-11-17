package io.mockx.dto.requestlog;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class RequestLogSettingsView {
    private int retentionHours;
    private int maximumPageSize;
}
