package org.openelisglobal.testadditionalfield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadPayload;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadService;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.dao.AnalysisAdditionalFieldFileDAO;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
public class TestDocumentFileService {
    private final AnalysisAdditionalFieldFileDAO files;
    private final TemporaryDocumentUploadService uploads;

    public TestDocumentFileService(AnalysisAdditionalFieldFileDAO files, TemporaryDocumentUploadService uploads) {
        this.files = files;
        this.uploads = uploads;
    }

    public void validate(TestAdditionalFieldPayload field, TemporaryDocumentUploadPayload file) {
        var config = TestDocumentConfig.parse(field.getMetadataJson());
        if (StringUtils.isBlank(file.getFileName()) || file.getContent() == null || file.getContent().length == 0)
            throw new IllegalArgumentException("result.document.upload.empty");
        if (file.getContent().length > config.maxSizeMb() * 1024L * 1024L)
            throw new IllegalArgumentException("result.document.upload.tooLarge");
        if (StringUtils.isNotBlank(file.getFileType())
                && config.mimeTypes().stream().noneMatch(type -> type.equalsIgnoreCase(file.getFileType())))
            throw new IllegalArgumentException("result.document.upload.unsupportedType");
        file.setFileType(StringUtils.defaultIfBlank(file.getFileType(), config.mimeTypes().get(0)));
        file.setFileSize((long) file.getContent().length);
    }

    public String persistUpload(TestAdditionalFieldPayload field, Integer analysisId, String token, String userId) {
        var uploaded = uploads.get("test-additional-field", token)
                .orElseThrow(() -> new IllegalArgumentException("result.document.upload.expired"));
        if (!(analysisId + ":" + field.getId()).equals(uploaded.getContextKey()))
            throw new IllegalArgumentException("result.document.upload.invalidReference");
        validate(field, uploaded);
        var file = files.findFile(analysisId, field.getId()).orElseGet(AnalysisAdditionalFieldFile::new);
        file.setAnalysisId(analysisId);
        file.setFieldDefinitionId(field.getId());
        file.setFileName(uploaded.getFileName());
        file.setFileType(uploaded.getFileType());
        file.setFileContent(uploaded.getContent());
        file.setSysUserId(userId);
        if (file.getId() == null)
            file.setId(files.insert(file));
        else
            files.update(file);
        try {
            String reference = new ObjectMapper().writeValueAsString(
                    Map.of("fileId", file.getId(), "revision", UUID.randomUUID().toString(), "fileName",
                            file.getFileName(), "fileType", file.getFileType(), "fileSize", uploaded.getFileSize()));
            if (TransactionSynchronizationManager.isSynchronizationActive())
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        uploads.remove("test-additional-field", token);
                    }
                });
            return reference;
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Cannot encode document reference", ex);
        }
    }

    public void delete(Integer analysisId, Integer definitionId) {
        files.deleteFile(analysisId, definitionId);
    }

    @Transactional(readOnly = true)
    public Optional<TemporaryDocumentUploadPayload> read(Integer analysisId, Integer definitionId) {
        return files.findFile(analysisId, definitionId).map(file -> {
            var payload = new TemporaryDocumentUploadPayload();
            payload.setFileName(file.getFileName());
            payload.setFileType(file.getFileType());
            payload.setContent(file.getFileContent());
            payload.setFileSize((long) file.getFileContent().length);
            return payload;
        });
    }
}
