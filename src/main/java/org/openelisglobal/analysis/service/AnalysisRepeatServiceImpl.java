package org.openelisglobal.analysis.service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.openelisglobal.analysis.dao.AnalysisDAO;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.util.DateUtil;
import org.openelisglobal.test.beanItems.TestResultItem;
import org.openelisglobal.testadditionalfield.service.AdditionalFieldConflictException;
import org.openelisglobal.testadditionalfield.util.FieldVersion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A repeat is a new execution; the previous result and its consumed sample
 * remain immutable history.
 */
@Service
@Transactional
public class AnalysisRepeatServiceImpl implements AnalysisRepeatService {
    private final AnalysisDAO analysisDAO;
    private final AnalysisService analysisService;
    private final IStatusService statuses;

    public AnalysisRepeatServiceImpl(AnalysisDAO analysisDAO, AnalysisService analysisService,
            IStatusService statuses) {
        this.analysisDAO = analysisDAO;
        this.analysisService = analysisService;
        this.statuses = statuses;
    }

    private boolean pending(Analysis analysis) {
        return analysis != null && statuses.matches(analysis.getStatusId(), AnalysisStatus.BiologistRejected);
    }

    @Override
    public void prepareForResultEntry(List<TestResultItem> items, String actorId) {
        Map<String, Analysis> attempts = new HashMap<>();
        for (TestResultItem item : items.stream().sorted(Comparator.comparing(TestResultItem::getAnalysisId))
                .toList()) {
            Analysis existingAttempt = attempts.get(item.getAnalysisId());
            if (existingAttempt != null) {
                if (!item.isRepeatRequested() || !existingAttempt.getTest().getId().equals(item.getTestId())) {
                    throw new AdditionalFieldConflictException("RESULT_FIELD_SNAPSHOT_REQUIRED", List.of());
                }
                prepareItemForAttempt(item, existingAttempt);
                continue;
            }
            Analysis previous = analysisDAO.getForRepeatUpdate(item.getAnalysisId());
            if (previous == null || previous.getTest() == null
                    || !previous.getTest().getId().equals(item.getTestId())) {
                throw new IllegalArgumentException("Invalid analysis for result entry");
            }
            if (analysisDAO.getRepeatForAnalysis(previous.getId()) != null
                    || (item.isRepeatRequested() && !pending(previous))) {
                throw new AdditionalFieldConflictException("RESULT_FIELD_SNAPSHOT_REQUIRED", List.of());
            }
            if (!pending(previous))
                continue;
            // Require the blank repeat form, not a page opened before validation requested
            // a repeat.
            if (!item.isRepeatRequested() || previous.getDeliveredDate() != null) {
                throw new AdditionalFieldConflictException("RESULT_FIELD_SNAPSHOT_REQUIRED", List.of());
            }
            Analysis next = new Analysis();
            next.setRepeatOfAnalysisId(previous.getId());
            next.setSampleItem(previous.getSampleItem());
            next.setTest(previous.getTest());
            next.setTestSection(previous.getTestSection());
            next.setAnalysisType(previous.getAnalysisType());
            next.setMethod(previous.getMethod());
            next.setPanel(previous.getPanel());
            next.setParentAnalysis(previous.getParentAnalysis());
            next.setParentResult(previous.getParentResult());
            next.setSampleTypeName(previous.getSampleTypeName());
            next.setIsReportable(previous.getIsReportable());
            next.setRevision(String
                    .valueOf(Integer.parseInt(previous.getRevision() == null ? "0" : previous.getRevision()) + 1));
            next.setStatusId(statuses.getStatusID(AnalysisStatus.NotStarted));
            next.setStartedDate(Date.valueOf(LocalDate.now()));
            next.setSysUserId(actorId);
            analysisService.insert(next);
            attempts.put(previous.getId(), next);
            prepareItemForAttempt(item, next);
        }
    }

    private void prepareItemForAttempt(TestResultItem item, Analysis next) {
        item.setAnalysisId(next.getId());
        item.setRepeatOfAnalysisId(next.getRepeatOfAnalysisId());
        item.setResult(null);
        item.setResultId(null);
        item.setQualifiedResultId(null);
        item.setAdditionalFieldChanges(null);
        // The new attempt is empty. Never copy the previous attempt's answers or
        // consumption.
        Map<String, String> versions = new HashMap<>();
        item.getAdditionalFieldValues().keySet().forEach(key -> versions.put(key, FieldVersion.of(null)));
        item.setAdditionalFieldVersions(versions);
        item.setAdditionalFieldShadowValues(new HashMap<>());
    }

    @Override
    @Transactional(readOnly = true)
    public void preparePendingResult(TestResultItem item, Analysis analysis) {
        item.setRepeatOfAnalysisId(analysis.getRepeatOfAnalysisId());
        if (!pending(analysis))
            return;
        item.setRepeatRequested(true);
        item.setRepeatOfAnalysisId(analysis.getId());
        item.setResult(null);
        item.setResultId(null);
        item.setQualifiedResultId(null);
        item.setTechnicianSignatureId(null);
        item.setTestKitId(null);
        item.setTestKitInventoryId(null);
        item.setReferralId(null);
        item.setReferredOut(false);
        item.setShadowReferredOut(false);
        item.setResultEntryAction("enter");
        item.setResultValue("");
        item.setShadowResultValue("");
        item.setMultiSelectResultValues("");
        item.setQualifiedResultValue("");
        item.setDefaultResultValue("");
        item.setAdditionalFieldValues(new HashMap<>());
        item.setAdditionalFieldShadowValues(new HashMap<>());
        Map<String, String> versions = new HashMap<>();
        item.getAdditionalFieldDefinitions().forEach(field -> versions.put(field.getFieldKey(), FieldVersion.of(null)));
        item.setAdditionalFieldVersions(versions);
        item.setTestDate(DateUtil.getCurrentDateAsText());
        item.setResultFile(new TestResultItem.ResultFileForm());
        item.setSampleUsageQuantity(null);
        item.setSampleUsageLocked(false);
        item.setParentSampleUsageQuantity(null);
        item.setParentSampleUsageLocked(false);
        item.setParentUsageBlockName(null);
        item.setBlockSampleUsages(new java.util.ArrayList<>());
        item.setTubeLabels(new HashMap<>());
        item.setFailedValidation(false);
    }
}
