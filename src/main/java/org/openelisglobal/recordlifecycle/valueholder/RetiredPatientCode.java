package org.openelisglobal.recordlifecycle.valueholder;

import jakarta.persistence.*;
import org.openelisglobal.common.valueholder.BaseObject;

@Entity
@Table(name = "retired_patient_code")
public class RetiredPatientCode extends BaseObject<String> {
    @Id
    @Column(name = "id")
    private String id;
    @Column(name = "prefix", nullable = false)
    private Long prefix;
    @Column(name = "operation_id", nullable = false)
    private String operationId;

    @Override
    public String getId() {
        return id;
    }

    @Override
    public void setId(String value) {
        id = value;
    }

    public Long getPrefix() {
        return prefix;
    }

    public void setPrefix(Long value) {
        prefix = value;
    }

    public String getOperationId() {
        return operationId;
    }

    public void setOperationId(String value) {
        operationId = value;
    }
}
