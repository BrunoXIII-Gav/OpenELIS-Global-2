package org.openelisglobal.resultlifecycle.valueholder;

import jakarta.persistence.*;
import java.sql.Timestamp;
import org.hibernate.annotations.Type;
import org.openelisglobal.common.valueholder.BaseObject;

/**
 * Terminal disposition of a result. Its clinical values and approvals remain
 * intact.
 */
@Entity
@Table(name = "result_lifecycle_event")
public class ResultLifecycleEvent extends BaseObject<String> {
    @Id
    @Column(name = "id", length = 36)
    private String id;
    @Column(name = "analysis_id", nullable = false, unique = true)
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String analysisId;
    @Column(name = "replacement_analysis_id")
    @Type(type = "org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType")
    private String replacementAnalysisId;
    @Column(name = "previous_status_id")
    private String previousStatusId;
    @Column(name = "canceled_status_id", nullable = false)
    private String canceledStatusId;
    @Column(name = "kind", nullable = false)
    private String kind;
    @Column(name = "reason", nullable = false, length = 2000)
    private String reason;
    @Column(name = "actor_id", nullable = false)
    private String actorId;
    @Column(name = "occurred_at", nullable = false)
    private Timestamp occurredAt;

    @Override
    public String getId() {
        return id;
    }

    @Override
    public void setId(String v) {
        id = v;
    }

    public String getAnalysisId() {
        return analysisId;
    }

    public void setAnalysisId(String v) {
        analysisId = v;
    }

    public String getReplacementAnalysisId() {
        return replacementAnalysisId;
    }

    public void setReplacementAnalysisId(String v) {
        replacementAnalysisId = v;
    }

    public String getPreviousStatusId() {
        return previousStatusId;
    }

    public void setPreviousStatusId(String v) {
        previousStatusId = v;
    }

    public String getCanceledStatusId() {
        return canceledStatusId;
    }

    public void setCanceledStatusId(String v) {
        canceledStatusId = v;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String v) {
        kind = v;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String v) {
        reason = v;
    }

    public String getActorId() {
        return actorId;
    }

    public void setActorId(String v) {
        actorId = v;
    }

    public Timestamp getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Timestamp v) {
        occurredAt = v;
    }
}
