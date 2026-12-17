package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.service.security.ApiKeyAuthenticationFilter;
import io.mockx.service.service.security.CsrfOriginGuardFilter;
import io.mockx.service.service.security.AdminJwtAuthenticationFilter;
import io.mockx.service.service.security.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.controller.HealthController;
import io.mockx.service.service.HealthService;

@Import(HealthService.class)
@WebMvcTest(value = HealthController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {ApiKeyAuthenticationFilter.class, JwtAuthenticationFilter.class,
                        AdminJwtAuthenticationFilter.class, CsrfOriginGuardFilter.class}))
@AutoConfigureMockMvc(addFilters = false)
class HealthControllerTest {

    @MockitoBean
    private ApplicationAvailability availability;

    @Test
    void healthIsPubliclyReachable() throws Exception {
        when(availability.getLivenessState()).thenReturn(LivenessState.CORRECT);

        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()))
                .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    void brokenLivenessIsReportedAsDown() throws Exception {
        when(availability.getLivenessState()).thenReturn(LivenessState.BROKEN);

        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DOWN"));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private MockMvc mvc;
}
