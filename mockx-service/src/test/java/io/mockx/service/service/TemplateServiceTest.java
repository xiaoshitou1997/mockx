package io.mockx.service.service;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.common.web.PageResp;
import io.mockx.service.response.template.EndpointTemplate;
import io.mockx.service.response.template.SceneTemplate;
import io.mockx.service.response.template.ServerTemplate;
import io.mockx.service.response.template.PageTemplateItem;
import io.mockx.service.response.template.GetTemplateResp;
import io.mockx.service.entity.TemplateEndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.entity.TemplateSceneEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.TemplateEndpointRepository;
import io.mockx.service.repository.TemplateRepository;
import io.mockx.service.repository.TemplateSceneRepository;
import io.mockx.service.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.TemplateErrorCodeEnum;
import io.mockx.service.service.TemplateService;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class TemplateServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock TemplateRepository templateRepository;
    @Mock TemplateEndpointRepository templateEndpointRepository;
    @Mock TemplateSceneRepository templateSceneRepository;
    @Mock ServerRepository serverRepository;
    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock WorkspaceService workspaceService;

    private TemplateService service() {
        return new TemplateService(templateRepository, templateEndpointRepository, templateSceneRepository,
                serverRepository, endpointRepository, sceneRepository, workspaceService);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(long userId, boolean admin) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new UserPrincipal(userId, "u" + userId, admin ? "SUPER" : "USER"),
                        null, Collections.emptyList()));
    }

    private TemplateEntity template(long id, String name, ProtocolEnum protocol, String category, TemplateScopeEnum scope) {
        TemplateEntity t = new TemplateEntity();
        t.setId(id); t.setName(name); t.setProtocol(protocol); t.setCategory(category); t.setScope(scope);
        return t;
    }

    @Test
    void pageDelegatesFiltersAndPaginationForNonAdmin() {
        authenticate(2L, false);
        TemplateEntity mine = template(3L, "c", ProtocolEnum.HTTP, "web", TemplateScopeEnum.USER);
        when(templateRepository.findPage(eq(Collections.singletonList(TemplateScopeEnum.SYSTEM.name())),
                eq(TemplateScopeEnum.USER.name()), eq(2L), eq("billing"), eq(ProtocolEnum.HTTP.name()), eq("web"),
                eq(TemplateScopeEnum.USER.name()), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(mine)));

        PageResp<PageTemplateItem> result = service().page(
                2, 25, " billing ", ProtocolEnum.HTTP, " web ", TemplateScopeEnum.USER);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(templateRepository).findPage(eq(Collections.singletonList(TemplateScopeEnum.SYSTEM.name())),
                eq(TemplateScopeEnum.USER.name()), eq(2L), eq("billing"), eq(ProtocolEnum.HTTP.name()), eq("web"),
                eq(TemplateScopeEnum.USER.name()), pageable.capture());
        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getItems().get(0).getId()).isEqualTo(mine.getId());
        assertThat(result.getItems().get(0).getName()).isEqualTo(mine.getName());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(25);
    }

    @Test
    void pageUsesSystemPlusOwnVisibilityForAdmin() {
        // 动线分离（2026-12-19）：admin 模板市场=系统模板+自己创建的（不再看全平台用户模板）
        authenticate(1L, true);
        TemplateEntity sys = template(1L, "a", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM);
        when(templateRepository.findPage(eq(Collections.singletonList(TemplateScopeEnum.SYSTEM.name())),
                eq(TemplateScopeEnum.USER.name()), eq(1L), isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(sys)));

        PageResp<PageTemplateItem> result = service().page(0, 0, null, null, null, null);

        assertThat(result.getItems().size()).isEqualTo(1);
        ArgumentCaptor<Pageable> normalized = ArgumentCaptor.forClass(Pageable.class);
        verify(templateRepository).findPage(eq(Collections.singletonList(TemplateScopeEnum.SYSTEM.name())),
                eq(TemplateScopeEnum.USER.name()), eq(1L), isNull(), isNull(), isNull(), isNull(), normalized.capture());
        assertThat(normalized.getValue().getPageNumber()).isEqualTo(0);
        assertThat(normalized.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void rejectsReadingAnotherUsersTemplate() {
        authenticate(2L, false);
        TemplateEntity other = template(7L, "private", ProtocolEnum.HTTP, null, TemplateScopeEnum.USER);
        other.setUserId(1L);
        when(templateRepository.findById(7L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service().detail(7L))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
        assertThatThrownBy(() -> service().exportTemplate(7L))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
        assertThatThrownBy(() -> service().instantiate(7L, 5L, "server", null))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
    }

    @Test
    void getOrThrowMissingThrowsNotFound() {
        when(templateRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().getOrThrow(7L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(TemplateErrorCodeEnum.TEMPLATE_NOT_FOUND);
    }

    @Test
    void detailAssemblesEndpointsAndScenes() {
        TemplateEntity t = template(1L, "t", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setTemplateId(1L); ep.setName("ep");
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setId(100L); sc.setTemplateEndpointId(10L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findTop200ByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(Collections.singletonList(10L))).thenReturn(Collections.singletonList(sc));

        GetTemplateResp view = service().detail(1L);

        assertThat(view.getId()).isEqualTo(1L);
        assertThat(view.getName()).isEqualTo("t");
        assertThat(view.getEndpoints().size()).isEqualTo(1);
        assertThat(view.getEndpoints().get(0).getScenes().size()).isEqualTo(1);
    }

    @Test
    void exportTemplateBuildsRoundTripDto() {
        TemplateEntity t = template(1L, "t", ProtocolEnum.HTTP, "web", TemplateScopeEnum.SYSTEM);
        t.setDescription("description");
        t.setPanelsJson("[{\"title\":\"Stats\",\"type\":\"stat\"}]");
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setTemplateId(1L); ep.setName("ep"); ep.setResponseMode(ResponseModeEnum.SCENE);
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setId(100L); sc.setTemplateEndpointId(10L); sc.setName("scene");
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findTop200ByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(Collections.singletonList(10L))).thenReturn(Collections.singletonList(sc));

        ServerTemplate exported = service().exportTemplate(1L);

        assertThat(exported.getName()).isEqualTo("t");
        assertThat(exported.getProtocol()).isEqualTo("HTTP");
        assertThat(exported.getEndpoints().get(0).getName()).isEqualTo("ep");
        assertThat(exported.getEndpoints().get(0).getScenes().get(0).getName()).isEqualTo("scene");
        assertThat(exported.getPanels().get(0).getTitle()).isEqualTo("Stats");
    }

    @Test
    void instantiateCreatesServerAndEndpoints() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM);
        t.setHost("0.0.0.0"); t.setPort(8080);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setName("ep"); ep.setRoute(mapOf("path", "/a"));
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setTemplateEndpointId(10L);
        sc.setName("s");
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(Collections.singletonList(10L))).thenReturn(Collections.singletonList(sc));
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        when(serverRepository.findOccupiedPortsInRange(8080, 8180)).thenReturn(java.util.Set.of());
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(99L); return s;
        });
        when(endpointRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sceneRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Long serverId = service().instantiate(1L, 5L, "svc", null).getServerId();

        assertThat(serverId).isEqualTo(99L);
        verify(workspaceService).requireWrite(5L);
        verify(endpointRepository).save(any());
        verify(sceneRepository).save(any());
    }

    @Test
    void instantiateResolvesPortConflictWithinRange() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM);
        t.setPort(8080);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.emptyList());
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        when(serverRepository.findOccupiedPortsInRange(8080, 8180)).thenReturn(java.util.Set.of(8080));
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(99L); return s;
        });

        Long serverId = service().instantiate(1L, 5L, null, null).getServerId();

        assertThat(serverId).isEqualTo(99L);
    }

    @Test
    void instantiateThrowsWhenNoPortAvailable() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM);
        t.setPort(8080);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.emptyList());
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        java.util.Set<Integer> preferredRange = new java.util.HashSet<>();
        for (int port = 9000; port < 9100; port++) {
            preferredRange.add(port);
        }
        java.util.Set<Integer> fallbackRange = new java.util.HashSet<>();
        for (int port = 9000; port < 10000; port++) {
            fallbackRange.add(port);
        }
        when(serverRepository.findOccupiedPortsInRange(9000, 9100)).thenReturn(preferredRange);
        when(serverRepository.findOccupiedPortsInRange(9000, 10000)).thenReturn(fallbackRange);

        ServiceException e = catchThrowableOfType(() -> service().instantiate(1L, 5L, "svc", 9000), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.PORT_IN_USE);
    }

    @Test
    void importTemplateCreatesNewUserTemplate() {
        authenticate(2L, false);
        ServerTemplate dto = new ServerTemplate();
        dto.setName("imp"); dto.setProtocol("HTTP");
        EndpointTemplate ep = new EndpointTemplate();
        ep.setName("ep"); ep.setRoute(mapOf("path", "/a"));
        SceneTemplate sc = new SceneTemplate();
        sc.setName("s");
        ep.setScenes(Collections.singletonList(sc));
        dto.setEndpoints(Collections.singletonList(ep));
        when(templateRepository.findByNameAndScopeAndUserId("imp", TemplateScopeEnum.USER, 2L)).thenReturn(Optional.empty());
        when(templateRepository.save(any())).thenAnswer(inv -> {
            TemplateEntity t = inv.getArgument(0); t.setId(8L); return t;
        });
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(8L)).thenReturn(Collections.emptyList());
        when(templateEndpointRepository.save(any())).thenAnswer(inv -> {
            TemplateEndpointEntity e = inv.getArgument(0); e.setId(80L); return e;
        });
        when(templateSceneRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Long id = service().importTemplate(dto).getTemplateId();

        assertThat(id).isEqualTo(8L);
        verify(templateEndpointRepository).save(any());
        verify(templateSceneRepository).save(any());
    }

    @Test
    void importTemplateUpdatesExisting() {
        authenticate(2L, false);
        ServerTemplate dto = new ServerTemplate();
        dto.setName("imp"); dto.setProtocol("COAP");
        dto.setEndpoints(Collections.emptyList());
        TemplateEntity existed = template(8L, "imp", ProtocolEnum.HTTP, null, TemplateScopeEnum.USER);
        when(templateRepository.findByNameAndScopeAndUserId("imp", TemplateScopeEnum.USER, 2L)).thenReturn(Optional.of(existed));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(8L)).thenReturn(Collections.emptyList());

        Long id = service().importTemplate(dto).getTemplateId();

        assertThat(id).isEqualTo(8L);
        assertThat(existed.getProtocol()).isEqualTo(ProtocolEnum.COAP);
        assertThat(existed.getScope()).isEqualTo(TemplateScopeEnum.USER);
    }

    @Test
    void deleteRejectsSystemTemplate() {
        when(templateRepository.findById(1L)).thenReturn(Optional.of(template(1L, "s", ProtocolEnum.HTTP, null, TemplateScopeEnum.SYSTEM)));
        ServiceException e = catchThrowableOfType(() -> service().delete(1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(TemplateErrorCodeEnum.SYSTEM_TEMPLATE_CANNOT_DELETE);
    }

    @Test
    void deleteRejectsNonOwnerUserTemplate() {
        authenticate(9L, false);
        TemplateEntity t = template(1L, "s", ProtocolEnum.HTTP, null, TemplateScopeEnum.USER);
        t.setUserId(1L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        ServiceException e = catchThrowableOfType(() -> service().delete(1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
    }

    @Test
    void deleteRemovesOwnedUserTemplate() {
        authenticate(1L, false);
        TemplateEntity t = template(1L, "s", ProtocolEnum.HTTP, null, TemplateScopeEnum.USER);
        t.setUserId(1L);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));

        service().delete(1L);

        verify(templateSceneRepository).deleteByTemplateEndpointIdIn(java.util.List.of(10L));
        verify(templateEndpointRepository).deleteByTemplateId(1L);
        verify(templateRepository).delete(t);
    }

    @Test
    void upsertBuiltinSavesSystemTemplate() {
        ServerTemplate dto = new ServerTemplate();
        dto.setName("builtin"); dto.setProtocol("HTTP");
        dto.setEndpoints(Collections.emptyList());
        when(templateRepository.findByNameAndScope("builtin", TemplateScopeEnum.SYSTEM)).thenReturn(Optional.empty());
        when(templateRepository.save(any())).thenAnswer(inv -> {
            TemplateEntity t = inv.getArgument(0); t.setId(1L); return t;
        });
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.emptyList());

        service().upsertBuiltin(dto);
    }

    private static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }
}
