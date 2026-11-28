package io.mockx.entity;

import lombok.Data;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDateTime;

/**
 * 业务表公共基类：主键、审计时间与审计操作人。
 *
 * <p>审计字段集按团队基线（java-guide「数据库与事务」）：{@code created_at}/{@code updated_at}
 * 由 {@link AuditingEntityListener} 自动填充，{@code created_by}/{@code updated_by} 由
 * {@code AuditorAware} 从认证上下文解析（见 {@code JpaAuditingConfig}）。
 * 同一组字段只在此声明一次，业务实体继承取得。</p>
 *
 * <p>时间类型说明：当前列类型为 PostgreSQL {@code timestamp(6)}（无时区），实体用
 * {@link LocalDateTime}；服务端与数据库时区统一为 Asia/Shanghai（见 HLD 运行期约定），
 * 跨时区对外展示由前端按浏览器时区换算。切换 {@code timestamptz}/{@code Instant}
 * 属存量基线迁移（需列类型变更 + 历史数据回填），已登记为后续技术债。</p>
 */
@Data
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** 创建人用户 ID；启动期播种等无认证主体的写入保持为空。 */
    @CreatedBy
    @Column(name = "created_by")
    private Long createdBy;

    /** 最后修改人用户 ID；无认证主体的写入保持为空。 */
    @LastModifiedBy
    @Column(name = "updated_by")
    private Long updatedBy;
}
