package io.mockx.service;

import io.mockx.dto.requestlog.VerificationResult;
import io.mockx.dto.requestlog.VerifyRequest;
import io.mockx.entity.RequestLogEntity;
import io.mockx.repository.RequestLogRepository;
import io.mockx.util.MatchUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class RequestVerificationService {

    private final RequestLogRepository requestLogRepository;
    private final ServerService serverService;

    public RequestVerificationService(RequestLogRepository requestLogRepository, ServerService serverService) {
        this.requestLogRepository = requestLogRepository;
        this.serverService = serverService;
    }

    // readOnly 事务：日志载荷为 @Lob（PostgreSQL oid），读取要求非 auto-commit 连接
    @Transactional(readOnly = true)
    public VerificationResult verify(long serverId, VerifyRequest request) {
        serverService.getOrThrow(serverId);
        List<RequestLogEntity> candidates;
        if (request.getSinceMinutes() != null && request.getSinceMinutes() > 0) {
            LocalDateTime since = LocalDateTime.now().minusMinutes(request.getSinceMinutes());
            candidates = requestLogRepository.findByServerIdSince(serverId, since);
        } else {
            candidates = requestLogRepository.findByServerId(serverId);
        }
        long matched = candidates.stream()
                .filter(log -> MatchUtils.matches(request.getCondition(), log.getRequestPayload()))
                .count();
        boolean matches = (request.getExactly() == null || matched == request.getExactly())
                && (request.getMinCount() == null || matched >= request.getMinCount())
                && (request.getMaxCount() == null || matched <= request.getMaxCount());
        return new VerificationResult(matched, request.getMinCount(), request.getMaxCount(), request.getExactly(), matches);
    }
}
