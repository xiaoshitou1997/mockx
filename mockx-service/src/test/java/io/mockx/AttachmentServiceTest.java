package io.mockx;

import io.mockx.service.entity.AttachmentEntity;
import io.mockx.service.enums.AttachmentParseStatusEnum;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.security.UserPrincipal;
import io.mockx.service.service.AttachmentParserService;
import io.mockx.service.service.AttachmentService;
import io.mockx.service.service.AttachmentTxService;
import io.mockx.service.integration.oss.OssClient;
import io.mockx.service.service.ServerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Collections;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.ArgumentCaptor;

class AttachmentServiceTest {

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
        attachment.setParseStatus(AttachmentParseStatusEnum.READY);
        when(attachmentRepository.findTop200ByUserIdOrderByIdDesc(3L)).thenReturn(Collections.singletonList(attachment));
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "Payments API"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new UserPrincipal(3L, "user", null), null));
        AttachmentService service = new AttachmentService(attachmentRepository, serverService,
                mock(OssClient.class), mock(AttachmentParserService.class), txService(attachmentRepository));

        assertThat(service.listUserAttachments().getItems().get(0).getParseStatus()).isEqualTo(AttachmentParseStatusEnum.READY);
        verify(attachmentRepository).findTop200ByUserIdOrderByIdDesc(3L);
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
                mock(OssClient.class), parser, txService(attachmentRepository));

        service.uploadConversationAttachments(4L, 6L, 20L,
                Collections.singletonList(new MockMultipartFile("files", "contract.txt", "text/plain", "GET /health".getBytes("UTF-8"))));

        ArgumentCaptor<AttachmentEntity> attachmentCaptor = ArgumentCaptor.forClass(AttachmentEntity.class);
        verify(attachmentRepository).save(attachmentCaptor.capture());
        assertThat(attachmentCaptor.getValue().getMessageId()).isEqualTo(20L);
        assertThat(attachmentCaptor.getValue().getConversationId()).isEqualTo(6L);
    }

    @Test
    void deleteServerAttachmentsRemovesRowsAndObjects() {
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        OssClient ossClient = mock(OssClient.class);
        AttachmentTxService txService = mock(AttachmentTxService.class);
        AttachmentEntity attachment = new AttachmentEntity();
        attachment.setId(2L);
        attachment.setServerId(4L);
        attachment.setObjectKey("mockx/4/reference.pdf");
        java.util.List<AttachmentEntity> attachments = Collections.singletonList(attachment);
        when(attachmentRepository.findByServerId(4L)).thenReturn(attachments);
        AttachmentService service = new AttachmentService(attachmentRepository, mock(ServerService.class),
                ossClient, mock(AttachmentParserService.class), txService);

        service.deleteServerAttachments(4L);

        verify(txService).deleteByIds(attachments);
        verify(ossClient).remove("mockx/4/reference.pdf");
    }
}
