package io.mockx;

import io.mockx.entity.AttachmentEntity;
import io.mockx.enums.AttachmentParseStatus;
import io.mockx.repository.AttachmentRepository;
import io.mockx.security.UserPrincipal;
import io.mockx.service.AttachmentParserService;
import io.mockx.service.AttachmentService;
import io.mockx.service.AttachmentTxService;
import io.mockx.service.S3CompatibleClient;
import io.mockx.service.ServerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.ArgumentCaptor;

class AttachmentServiceTest {
    /** 用真实 save 语义的 tx bean，避免 mock 掉被测的落库路径。 */
    private AttachmentTxService txService(AttachmentRepository attachmentRepository) {
        return new AttachmentTxService(attachmentRepository);
    }
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsOnlyCurrentUsersAttachmentsWithServerNames() {
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        AttachmentEntity attachment = new AttachmentEntity();
        attachment.setId(2L);
        attachment.setServerId(4L);
        attachment.setName("reference.pdf");
        attachment.setParseStatus(AttachmentParseStatus.READY);
        when(attachmentRepository.findByUserIdOrderByIdDesc(3L)).thenReturn(Collections.singletonList(attachment));
        when(serverService.namesByIds(any())).thenReturn(java.util.Map.of(4L, "Payments API"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new UserPrincipal(3L, "user", null), null));
        AttachmentService service = new AttachmentService(attachmentRepository, serverService,
                mock(S3CompatibleClient.class), mock(AttachmentParserService.class), txService(attachmentRepository));

        assertEquals(AttachmentParseStatus.READY, service.listUserAttachments().get(0).getParseStatus());
        verify(attachmentRepository).findByUserIdOrderByIdDesc(3L);
    }

    @Test
    void uploadConversationAttachmentsBindsAttachmentToMessage() throws Exception {
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        AttachmentParserService parser = mock(AttachmentParserService.class);
        when(parser.parse("text/plain", "contract.txt", "GET /health".getBytes("UTF-8"))).thenReturn("GET /health");
        when(attachmentRepository.save(any(AttachmentEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(3L, "user", null), null));
        AttachmentService service = new AttachmentService(attachmentRepository, serverService,
                mock(S3CompatibleClient.class), parser, txService(attachmentRepository));

        service.uploadConversationAttachments(4L, 6L, 20L,
                Collections.singletonList(new MockMultipartFile("files", "contract.txt", "text/plain", "GET /health".getBytes("UTF-8"))));

        ArgumentCaptor<AttachmentEntity> attachmentCaptor = ArgumentCaptor.forClass(AttachmentEntity.class);
        verify(attachmentRepository).save(attachmentCaptor.capture());
        assertEquals(20L, attachmentCaptor.getValue().getMessageId());
        assertEquals(6L, attachmentCaptor.getValue().getConversationId());
    }
}
