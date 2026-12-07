package io.mockx.service.service;

import io.mockx.service.response.permission.ListNavigationResponse;
import io.mockx.service.response.permission.NavigationEntry;
import io.mockx.service.response.permission.PermissionNode;
import io.mockx.service.response.permission.GetPermissionTreeResponse;
import io.mockx.service.entity.PermissionEntity;
import io.mockx.service.enums.PermissionNodeTypeEnum;
import io.mockx.service.repository.PermissionRepository;
import org.springframework.data.domain.PageRequest;
import io.mockx.service.security.PermissionResolver;
import io.mockx.service.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


@Service
public class PermissionTreeService {

    private final PermissionRepository permissionRepository;
    private final PermissionResolver permissionResolver;

    public PermissionTreeService(PermissionRepository permissionRepository, PermissionResolver permissionResolver) {
        this.permissionRepository = permissionRepository;
        this.permissionResolver = permissionResolver;
    }

    @Transactional(readOnly = true)
    public GetPermissionTreeResponse getTree() {
        List<PermissionEntity> points = permissionRepository.findAllByOrderBySortOrderAscIdAsc(PageRequest.of(0, PermissionRepository.MAX_PERMISSION_COUNT));
        Map<String, List<PermissionEntity>> byParent = new LinkedHashMap<>();
        for (PermissionEntity point : points) {
            byParent.computeIfAbsent(point.getParentCode(), key -> new ArrayList<>()).add(point);
        }
        List<PermissionNode> roots = byParent.getOrDefault(null, List.of()).stream()
                .map(point -> toNode(point, byParent))
                .toList();
        return new GetPermissionTreeResponse(roots);
    }

    @Transactional(readOnly = true)
    public ListNavigationResponse listNavigation() {
        return new ListNavigationResponse(listNavigation(SecurityUtils.current().getRole()));
    }

    @Transactional(readOnly = true)
    public List<NavigationEntry> listNavigation(String roleName) {
        Set<String> granted = permissionResolver.resolveGlobal(roleName);
        List<PermissionEntity> points = permissionRepository.findAllByOrderBySortOrderAscIdAsc(PageRequest.of(0, PermissionRepository.MAX_PERMISSION_COUNT));
        Map<String, List<PermissionEntity>> byParent = new LinkedHashMap<>();
        for (PermissionEntity point : points) {
            byParent.computeIfAbsent(point.getParentCode(), key -> new ArrayList<>()).add(point);
        }
        List<NavigationEntry> entries = new ArrayList<>();
        for (PermissionEntity directory : byParent.getOrDefault(null, List.of())) {
            for (PermissionEntity page : byParent.getOrDefault(directory.getCode(), List.of())) {
                if (page.getNodeType() != PermissionNodeTypeEnum.PAGE
                        || page.getRoutePath() == null || page.getRoutePath().isBlank()) {
                    continue;
                }
                if (!granted.contains(page.getCode())) {
                    continue;
                }
                entries.add(new NavigationEntry(page.getCode(), page.getRoutePath(),
                        page.getLabelKey(), page.getIconKey()));
            }
        }
        return entries;
    }

    private PermissionNode toNode(PermissionEntity point, Map<String, List<PermissionEntity>> byParent) {
        List<PermissionNode> children = byParent.getOrDefault(point.getCode(), List.of()).stream()
                .map(child -> toNode(child, byParent))
                .toList();
        return new PermissionNode(point.getCode(), point.getParentCode(), point.getNodeType().name(),
                point.getSortOrder(), point.getRoutePath(), point.getLabelKey(), point.getIconKey(), children);
    }
}
