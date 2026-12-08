package org.openelisglobal.testadditionalfield.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadPayload;
import org.openelisglobal.test.beanItems.TestResultItem;
import org.openelisglobal.testadditionalfield.bean.AnalysisFieldSnapshot;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldOptionPayload;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;

public interface TestAdditionalFieldService {

    default List<TestAdditionalFieldPayload> getFieldsForTest(String testId, boolean includeInactive) {
        return getFieldsForTest(testId, includeInactive, false);
    }

    List<TestAdditionalFieldPayload> getFieldsForTest(String testId, boolean includeInactive,
            boolean resolveUserOptions);

    Map<String, List<TestAdditionalFieldPayload>> getActiveFieldsForTests(List<String> testIds);

    void replaceFieldsForTest(String testId, List<TestAdditionalFieldPayload> payloads, String currentUserId);

    void replaceFieldsForTests(List<String> testIds, List<TestAdditionalFieldPayload> payloads, String currentUserId);

    AnalysisFieldSnapshot getAnalysisFieldSnapshot(String analysisId,
            List<TestAdditionalFieldPayload> fieldDefinitions);

    void prepareConcurrentUpdates(List<TestResultItem> items);

    Map<String, String> getAnalysisValuesForFields(String analysisId,
            List<TestAdditionalFieldPayload> fieldDefinitions);

    TemporaryDocumentUploadPayload prepareDocumentUpload(String analysisId, String testId, String fieldKey,
            String fileName, String fileType, long fileSize, byte[] content);

    Optional<TemporaryDocumentUploadPayload> getTemporaryDocumentUpload(String uploadToken);

    Optional<TemporaryDocumentUploadPayload> getAnalysisDocument(String analysisId, String fieldKey);

    void validateAndPersistAnalysisValues(String testId, String analysisId, Map<String, String> fieldValues,
            String currentUserId, Map<String, List<TestAdditionalFieldPayload>> activeFieldsByTestCache,
            boolean enforceRequired);

    TestAdditionalFieldPayload createField(TestAdditionalFieldPayload payload, String currentUserId);

    TestAdditionalFieldPayload updateField(Integer fieldId, TestAdditionalFieldPayload payload, String currentUserId);

    void deactivateField(Integer fieldId, String currentUserId);

    TestAdditionalFieldOptionPayload createOption(Integer fieldId, TestAdditionalFieldOptionPayload payload,
            String currentUserId);

    TestAdditionalFieldOptionPayload updateOption(Integer optionId, TestAdditionalFieldOptionPayload payload,
            String currentUserId);

    void deactivateOption(Integer optionId, String currentUserId);
}
