package io.mockx.service.service;

import io.mockx.service.entity.AttachmentEntity;
import io.mockx.service.repository.AttachmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AttachmentTxService {

    private final AttachmentRepository attachmentRepository;

    public AttachmentTxService(AttachmentRepository attachmentRepository) {
        this.attachmentRepository = attachmentRepository;
    }

    @Transactional
    public AttachmentEntity saveAttachment(AttachmentEntity entity) {
        return attachmentRepository.save(entity);
    }

    @Transactional
    public void deleteByIds(Iterable<AttachmentEntity> attachments) {
        attachmentRepository.deleteAll(attachments);
    }
}
