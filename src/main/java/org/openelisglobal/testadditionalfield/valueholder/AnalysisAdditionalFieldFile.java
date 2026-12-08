package org.openelisglobal.testadditionalfield.valueholder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Type;
import org.openelisglobal.common.valueholder.BaseObject;

/** Binary attachment; field values contain only its metadata and revision. */
@Entity
@Table(name = "analysis_additional_field_file")
@DynamicUpdate
public class AnalysisAdditionalFieldFile extends BaseObject<String> {
    @Id
    @GeneratedValue(generator = "analysis_field_file_uuid")
    @GenericGenerator(name = "analysis_field_file_uuid", strategy = "uuid2")
    @Column(length = 36)
    private String id;
    @Column(name = "analysis_id", nullable = false)
    private Integer analysisId;
    @Column(name = "field_def_id", nullable = false)
    private Integer fieldDefinitionId;
    @Column(name = "file_name", nullable = false)
    private String fileName;
    @Column(name = "file_type", nullable = false)
    private String fileType;
    @Column(name = "file_content", nullable = false)
    @Type(type = "org.hibernate.type.BinaryType")
    private byte[] fileContent;
    @Column(name = "sys_user_id", nullable = false)
    private Integer sysUserId;

    @Override
    public String getId() {
        return id;
    }

    @Override
    public void setId(String value) {
        id = value;
    }

    public Integer getAnalysisId() {
        return analysisId;
    }

    public void setAnalysisId(Integer value) {
        analysisId = value;
    }

    public Integer getFieldDefinitionId() {
        return fieldDefinitionId;
    }

    public void setFieldDefinitionId(Integer value) {
        fieldDefinitionId = value;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String value) {
        fileName = value;
    }

    public String getFileType() {
        return fileType;
    }

    public void setFileType(String value) {
        fileType = value;
    }

    public byte[] getFileContent() {
        return fileContent;
    }

    public void setFileContent(byte[] value) {
        fileContent = value;
    }

    @Override
    public String getSysUserId() {
        return sysUserId == null ? null : sysUserId.toString();
    }

    @Override
    public void setSysUserId(String value) {
        sysUserId = value == null ? null : Integer.valueOf(value);
    }
}
