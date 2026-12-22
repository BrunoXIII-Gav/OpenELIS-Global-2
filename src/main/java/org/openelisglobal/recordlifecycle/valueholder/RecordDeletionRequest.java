package org.openelisglobal.recordlifecycle.valueholder;

import jakarta.persistence.*;
import java.sql.Timestamp;
import org.openelisglobal.common.valueholder.BaseObject;

@Entity
@Table(name = "record_deletion_request")
public class RecordDeletionRequest extends BaseObject<String> {
    @Id
    @Column(name = "id")
    private String id;

    @Override
    public String getId() {
        return id;
    }

    @Override
    public void setId(String value) {
        id = value;
    }

    @Column(name = "target_type")
    private String targetType;

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String value) {
        targetType = value;
    }

    @Column(name = "target_id")
    private String targetId;

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String value) {
        targetId = value;
    }

    @Column(name = "reason", columnDefinition = "text")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String value) {
        reason = value;
    }

    @Column(name = "requested_by")
    private String requestedBy;

    public String getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(String value) {
        requestedBy = value;
    }

    @Column(name = "approved_by")
    private String approvedBy;

    public String getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(String value) {
        approvedBy = value;
    }

    @Column(name = "approval_reason", columnDefinition = "text")
    private String approvalReason;

    public String getApprovalReason() {
        return approvalReason;
    }

    public void setApprovalReason(String value) {
        approvalReason = value;
    }

    @Column(name = "status")
    private String status;

    public String getStatus() {
        return status;
    }

    public void setStatus(String value) {
        status = value;
    }

    @Column(name = "manifest", columnDefinition = "text")
    private String manifest;

    public String getManifest() {
        return manifest;
    }

    public void setManifest(String value) {
        manifest = value;
    }

    @Column(name = "fingerprint")
    private String fingerprint;

    public String getFingerprint() {
        return fingerprint;
    }

    public void setFingerprint(String value) {
        fingerprint = value;
    }

    @Column(name = "external_tasks", columnDefinition = "text")
    private String externalTasks;

    public String getExternalTasks() {
        return externalTasks;
    }

    public void setExternalTasks(String value) {
        externalTasks = value;
    }

    @Column(name = "external_resolution", columnDefinition = "text")
    private String externalResolution;

    public String getExternalResolution() {
        return externalResolution;
    }

    public void setExternalResolution(String value) {
        externalResolution = value;
    }

    @Column(name = "created_at")
    private Timestamp createdAt;

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp value) {
        createdAt = value;
    }

    @Column(name = "completed_at")
    private Timestamp completedAt;

    public Timestamp getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Timestamp value) {
        completedAt = value;
    }

    @Column(name = "execution_mode", nullable = false, length = 20)
    private String executionMode = "LEGACY";

    public String getExecutionMode() {
        return executionMode;
    }

    public void setExecutionMode(String value) {
        executionMode = value;
    }

    @Column(name = "clinical_data", nullable = false)
    private boolean clinicalData;

    public boolean isClinicalData() {
        return clinicalData;
    }

    public void setClinicalData(boolean value) {
        clinicalData = value;
    }
}
