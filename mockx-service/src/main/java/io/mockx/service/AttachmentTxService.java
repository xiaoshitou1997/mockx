package io.mockx.service;

import io.mockx.entity.AttachmentEntity;
import io.mockx.repository.AttachmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 附件落库的独立事务边界。
 *
 * <p>单独成 bean 的原因：{@code AttachmentService} 内的同类方法自调用不经过 Spring 代理，
 * {@code @Transactional} 不生效（编码规范条款 27 / spring-guide 事务条款）。S3 上传等网络 IO
 * 在事务外完成，只把数据库写入放进这里的短事务，避免网络 IO 长时间占用连接。</p>
 */
@Service
public class AttachmentTxService {

    private final AttachmentRepository attachmentRepository;

    public AttachmentTxService(AttachmentRepository attachmentRepository) {
        this.attachmentRepository = attachmentRepository;
    }

    @Transactional
    public AttachmentEntity saveInNewTransaction(AttachmentEntity entity) {
        return attachmentRepository.save(entity);
    }

    @Transactional
    public void deleteByIds(Iterable<AttachmentEntity> attachments) {
        attachmentRepository.deleteAll(attachments);
    }
}
