package io.mockx.service.config;

import io.mockx.service.config.RequestContext;
import org.springframework.core.task.TaskDecorator;



public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return RequestContext.wrap(runnable);
    }
}
