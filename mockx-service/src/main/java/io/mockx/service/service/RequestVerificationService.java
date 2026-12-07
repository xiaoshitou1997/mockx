package io.mockx.service.service;

import io.mockx.service.response.requestlog.VerifyServerRequestsResponse;
import io.mockx.service.request.requestlog.VerifyServerRequestsRequest;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.common.util.MatchUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.temporal.ChronoUnit;
import java.time.Instant;
import java.util.List;

import io.mockx.service.service.ServerService;

@Service
public class RequestVerificationService {

    private final RequestLogRepository requestLogRepository;
    private final ServerService serverService;

    public RequestVerificationService(RequestLogRepository requestLogRepository, ServerService serverService) {
        this.requestLogRepository = requestLogRepository;
        this.serverService = serverService;
    }

    private static final int MAX_CANDIDATES = 5000;

    @Transactional(readOnly = true)
    public VerifyServerRequestsResponse verifyRequest(long serverId, VerifyServerRequestsRequest request) {
        serverService.getOrThrow(serverId);
        Pageable limit = PageRequest.of(0, MAX_CANDIDATES);
        List<RequestLogEntity> candidates;
        if (request.getSinceMinutes() != null && request.getSinceMinutes() > 0) {
            Instant since = Instant.now().minus(request.getSinceMinutes(), ChronoUnit.MINUTES);
            candidates = requestLogRepository.findRecentByServerIdSince(serverId, since, limit);
        } else {
            candidates = requestLogRepository.findRecentByServerId(serverId, limit);
        }
        long matched = candidates.stream()
                .filter(log -> MatchUtils.matches(request.getCondition(), log.getRequestPayload()))
                .count();
        boolean matches = (request.getExactly() == null || matched == request.getExactly())
                && (request.getMinCount() == null || matched >= request.getMinCount())
                && (request.getMaxCount() == null || matched <= request.getMaxCount());
        return new VerifyServerRequestsResponse(matched, request.getMinCount(), request.getMaxCount(), request.getExactly(), matches);
    }
}
