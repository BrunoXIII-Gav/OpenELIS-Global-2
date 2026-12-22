package org.openelisglobal.orderlifecycle.valueholder;

import jakarta.persistence.*;
import java.sql.Timestamp;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Type;
import org.openelisglobal.common.valueholder.BaseObject;

@Getter
@Setter
@Entity
@Table(name = "order_lifecycle_event")
public class OrderLifecycleEvent extends BaseObject<String> {
    @Id
    @Column(length = 36)
    private String id;
    @Column(name = "operation_id", nullable = false, length = 36)
    private String operationId;
    @Column(name = "sample_id", nullable = false, unique = true)
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String sampleId;
    @Column(nullable = false, length = 2000)
    private String reason;
    @Column(name = "actor_id", nullable = false, length = 40)
    private String actorId;
    @Column(name = "actor_name", length = 256)
    private String actorName;
    @Column(name = "occurred_at", nullable = false)
    private Timestamp occurredAt;
}
