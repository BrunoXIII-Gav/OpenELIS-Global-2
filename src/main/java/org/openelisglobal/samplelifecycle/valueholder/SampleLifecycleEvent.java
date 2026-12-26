package org.openelisglobal.samplelifecycle.valueholder;

import jakarta.persistence.*;
import java.sql.Timestamp;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Type;
import org.openelisglobal.common.valueholder.BaseObject;

@Getter
@Setter
@Entity
@Table(name = "sample_lifecycle_event")
public class SampleLifecycleEvent extends BaseObject<String> {
    @Id
    @Column(length = 36)
    private String id;
    @Column(name = "operation_id", nullable = false, length = 36)
    private String operationId;
    @Column(name = "sample_item_id", nullable = false, unique = true)
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String sampleItemId;
    @Column(name = "root_sample_item_id", nullable = false)
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String rootSampleItemId;
    @Column(name = "previous_status_id")
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String previousStatusId;
    @Column(name = "canceled_status_id", nullable = false)
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String canceledStatusId;
    @Column(nullable = false, length = 2000)
    private String reason;
    @Column(name = "actor_id", nullable = false, length = 40)
    private String actorId;
    @Column(name = "actor_name", length = 256)
    private String actorName;
    @Column(name = "occurred_at", nullable = false)
    private Timestamp occurredAt;
}
