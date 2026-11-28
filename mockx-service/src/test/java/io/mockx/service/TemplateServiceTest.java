package io.mockx.service;

import io.mockx.common.web.Page;
import io.mockx.dto.template.EndpointTemplate;
import io.mockx.dto.template.SceneTemplate;
import io.mockx.dto.template.ServerTemplate;
import io.mockx.dto.template.TemplateSummaryView;
import io.mockx.dto.template.TemplateView;
import io.mockx.entity.TemplateEndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.entity.TemplateEntity;
import io.mockx.entity.TemplateSceneEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ResponseMode;
import io.mockx.enums.TemplateScope;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.TemplateEndpointRepository;
import io.mockx.repository.TemplateRepository;
import io.mockx.repository.TemplateSceneRepository;
import io.mockx.security.UserPrincipal;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TemplateServiceTest {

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
                        new UserPrincipal(userId, "u" + userId, admin ? "ADMIN" : "USER"),
                        null, Collections.emptyList()));
    }

    private TemplateEntity template(long id, String name, Protocol protocol, String category, TemplateScope scope) {
        TemplateEntity t = new TemplateEntity();
        t.setId(id); t.setName(name); t.setProtocol(protocol); t.setCategory(category); t.setScope(scope);
        return t;
    }

    @Test
    void pageDelegatesFiltersAndPaginationForNonAdmin() {
        authenticate(2L, false);
        TemplateEntity mine = template(3L, "c", Protocol.HTTP, "web", TemplateScope.USER);
        when(templateRepository.findPage(eq(Collections.singletonList(TemplateScope.SYSTEM)),
                eq(TemplateScope.USER), eq(2L), eq("billing"), eq(Protocol.HTTP), eq("web"),
                eq(TemplateScope.USER), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(mine)));

        Page<TemplateSummaryView> result = service().page(
                2, 25, " billing ", "http", " web ", "user");

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(templateRepository).findPage(eq(Collections.singletonList(TemplateScope.SYSTEM)),
                eq(TemplateScope.USER), eq(2L), eq("billing"), eq(Protocol.HTTP), eq("web"),
                eq(TemplateScope.USER), pageable.capture());
        assertEquals(1, result.getTotal());
        // 分页结构不回显 page/size：参数语义由 Pageable 捕获断言承担（pageNumber 0 基 + 钳制后 pageSize）
        assertEquals(mine.getId(), result.getRows().get(0).getId());
        assertEquals(mine.getName(), result.getRows().get(0).getName());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(25, pageable.getValue().getPageSize());
    }

    @Test
    void pageUsesSystemOnlyVisibilityForAdmin() {
        authenticate(1L, true);
        TemplateEntity sys = template(1L, "a", Protocol.HTTP, null, TemplateScope.SYSTEM);
        when(templateRepository.findPage(eq(Collections.singletonList(TemplateScope.SYSTEM)),
                eq(TemplateScope.USER), isNull(), isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(sys)));

        Page<TemplateSummaryView> result = service().page(0, 0, null, null, null, null);

        assertEquals(1, result.getRows().size());
        // page=0/size=0 经 PageUtils 归一为 page=1/size=1（Pageable 0 基：pageNumber=0、pageSize=1）
        ArgumentCaptor<Pageable> normalized = ArgumentCaptor.forClass(Pageable.class);
        verify(templateRepository).findPage(eq(Collections.singletonList(TemplateScope.SYSTEM)),
                eq(TemplateScope.USER), isNull(), isNull(), isNull(), isNull(), isNull(), normalized.capture());
        assertEquals(0, normalized.getValue().getPageNumber());
        assertEquals(1, normalized.getValue().getPageSize());
    }

    @Test
    void getOrThrowMissingThrowsNotFound() {
        when(templateRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class, () -> service().getOrThrow(7L));
        assertEquals(MockxErrorCodeEnum.TEMPLATE_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void detailAssemblesEndpointsAndScenes() {
        TemplateEntity t = template(1L, "t", Protocol.HTTP, null, TemplateScope.SYSTEM);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setTemplateId(1L); ep.setName("ep");
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setId(100L); sc.setTemplateEndpointId(10L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdOrderBySortOrderAscIdAsc(10L)).thenReturn(Collections.singletonList(sc));

        TemplateView view = service().detail(1L);

        assertEquals(1L, view.getSummary().getId());
        assertEquals("t", view.getSummary().getName());
        assertEquals(1, view.getEndpoints().size());
        assertEquals(1, view.getEndpoints().get(0).getScenes().size());
    }

    @Test
    void exportTemplateBuildsRoundTripDto() {
        TemplateEntity t = template(1L, "t", Protocol.HTTP, "web", TemplateScope.SYSTEM);
        t.setDescription("description");
        t.setPanelsJson("[{\"title\":\"Stats\",\"type\":\"stat\"}]");
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setTemplateId(1L); ep.setName("ep"); ep.setResponseMode(ResponseMode.SCENE);
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setId(100L); sc.setTemplateEndpointId(10L); sc.setName("scene");
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdOrderBySortOrderAscIdAsc(10L)).thenReturn(Collections.singletonList(sc));

        ServerTemplate exported = service().exportTemplate(1L);

        assertEquals("t", exported.getName());
        assertEquals("HTTP", exported.getProtocol());
        assertEquals("ep", exported.getEndpoints().get(0).getName());
        assertEquals("scene", exported.getEndpoints().get(0).getScenes().get(0).getName());
        assertEquals("Stats", exported.getPanels().get(0).getTitle());
    }

    @Test
    void instantiateCreatesServerAndEndpoints() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", Protocol.HTTP, null, TemplateScope.SYSTEM);
        t.setHost("0.0.0.0"); t.setPort(8080);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L); ep.setName("ep"); ep.setRoute(mapOf("path", "/a"));
        TemplateSceneEntity sc = new TemplateSceneEntity();
        sc.setName("s");
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));
        when(templateSceneRepository.findByTemplateEndpointIdOrderBySortOrderAscIdAsc(10L)).thenReturn(Collections.singletonList(sc));
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        when(serverRepository.countByPort(eq(8080), any())).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(99L); return s;
        });
        when(endpointRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sceneRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Long serverId = service().instantiate(1L, 5L, "svc", null);

        assertEquals(99L, serverId);
        verify(workspaceService).requireWrite(5L);
        verify(endpointRepository).save(any());
        verify(sceneRepository).save(any());
    }

    @Test
    void instantiateResolvesPortConflictWithinRange() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", Protocol.HTTP, null, TemplateScope.SYSTEM);
        t.setPort(8080);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.emptyList());
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        when(serverRepository.countByPort(eq(8080), any())).thenReturn(1L);
        when(serverRepository.countByPort(eq(8081), any())).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(99L); return s;
        });

        Long serverId = service().instantiate(1L, 5L, null, null);

        assertEquals(99L, serverId);
    }

    @Test
    void instantiateThrowsWhenNoPortAvailable() {
        authenticate(2L, false);
        TemplateEntity t = template(1L, "t", Protocol.HTTP, null, TemplateScope.SYSTEM);
        t.setPort(8080);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.emptyList());
        when(serverRepository.countByUserIdAndName(eq(5L), any(), any())).thenReturn(0L);
        when(serverRepository.countByPort(anyInt(), any())).thenReturn(1L);

        ServiceException e = assertThrows(ServiceException.class, () -> service().instantiate(1L, 5L, "svc", 9000));
        assertEquals(MockxErrorCodeEnum.PORT_IN_USE, e.getErrorCode());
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
        when(templateRepository.findByNameAndScope("imp", TemplateScope.USER)).thenReturn(Optional.empty());
        when(templateRepository.save(any())).thenAnswer(inv -> {
            TemplateEntity t = inv.getArgument(0); t.setId(8L); return t;
        });
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(8L)).thenReturn(Collections.emptyList());
        when(templateEndpointRepository.save(any())).thenAnswer(inv -> {
            TemplateEndpointEntity e = inv.getArgument(0); e.setId(80L); return e;
        });
        when(templateSceneRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Long id = service().importTemplate(dto);

        assertEquals(8L, id);
        verify(templateEndpointRepository).save(any());
        verify(templateSceneRepository).save(any());
    }

    @Test
    void importTemplateUpdatesExisting() {
        authenticate(2L, false);
        ServerTemplate dto = new ServerTemplate();
        dto.setName("imp"); dto.setProtocol("COAP");
        dto.setEndpoints(Collections.emptyList());
        TemplateEntity existed = template(8L, "imp", Protocol.HTTP, null, TemplateScope.USER);
        when(templateRepository.findByNameAndScope("imp", TemplateScope.USER)).thenReturn(Optional.of(existed));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(8L)).thenReturn(Collections.emptyList());

        Long id = service().importTemplate(dto);

        assertEquals(8L, id);
        assertEquals(Protocol.COAP, existed.getProtocol());
        assertEquals(TemplateScope.USER, existed.getScope());
    }

    @Test
    void deleteRejectsSystemTemplate() {
        when(templateRepository.findById(1L)).thenReturn(Optional.of(template(1L, "s", Protocol.HTTP, null, TemplateScope.SYSTEM)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().delete(1L));
        assertEquals(MockxErrorCodeEnum.SYSTEM_TEMPLATE_CANNOT_DELETE, e.getErrorCode());
    }

    @Test
    void deleteRejectsNonOwnerUserTemplate() {
        authenticate(9L, false);
        TemplateEntity t = template(1L, "s", Protocol.HTTP, null, TemplateScope.USER);
        t.setUserId(1L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        ServiceException e = assertThrows(ServiceException.class, () -> service().delete(1L));
        assertEquals(MockxErrorCodeEnum.TEMPLATE_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void deleteRemovesOwnedUserTemplate() {
        authenticate(1L, false);
        TemplateEntity t = template(1L, "s", Protocol.HTTP, null, TemplateScope.USER);
        t.setUserId(1L);
        TemplateEndpointEntity ep = new TemplateEndpointEntity();
        ep.setId(10L);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(t));
        when(templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(1L)).thenReturn(Collections.singletonList(ep));

        service().delete(1L);

        verify(templateSceneRepository).deleteByTemplateEndpointId(10L);
        verify(templateEndpointRepository).deleteByTemplateId(1L);
        verify(templateRepository).delete(t);
    }

    @Test
    void upsertBuiltinSavesSystemTemplate() {
        ServerTemplate dto = new ServerTemplate();
        dto.setName("builtin"); dto.setProtocol("HTTP");
        dto.setEndpoints(Collections.emptyList());
        when(templateRepository.findByNameAndScope("builtin", TemplateScope.SYSTEM)).thenReturn(Optional.empty());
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
