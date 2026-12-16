package org.openelisglobal.resultvalidation.service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.log.LogEvent;
import org.openelisglobal.common.services.IResultSaveService;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.ResultSaveService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.services.StatusService.OrderStatus;
import org.openelisglobal.common.services.registration.interfaces.IResultUpdate;
import org.openelisglobal.note.service.NoteService;
import org.openelisglobal.note.valueholder.Note;
import org.openelisglobal.notification.service.TestNotificationService;
import org.openelisglobal.notification.valueholder.NotificationConfigOption.NotificationNature;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowService;
import org.openelisglobal.result.service.ResultService;
import org.openelisglobal.result.valueholder.Result;
import org.openelisglobal.resultvalidation.bean.AnalysisItem;
import org.openelisglobal.sample.service.SampleService;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.spring.util.SpringContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResultValidationServiceImpl implements ResultValidationService {
    private final AlternateOrderFlowService alternateOrderFlowService;

    private final AnalysisValidationApprovalService approvalService;
    private final IStatusService statusService;
    private AnalysisService analysisService;
    private ResultService resultService;
    private NoteService noteService;
    private SampleService sampleService;
    private TestNotificationService testNotificationService;

    public ResultValidationServiceImpl(AnalysisService analysisService, ResultService resultService,
            NoteService noteService, SampleService sampleService, TestNotificationService testNotificationService,
            AnalysisValidationApprovalService approvalService, IStatusService statusService,
            AlternateOrderFlowService alternateOrderFlowService) {
        this.alternateOrderFlowService = alternateOrderFlowService;
        this.approvalService = approvalService;
        this.statusService = statusService;
        this.analysisService = analysisService;
        this.resultService = resultService;
        this.noteService = noteService;
        this.sampleService = sampleService;
        this.testNotificationService = testNotificationService;
    }

    @Override
    @Transactional
    public void persistdata(List<Result> deletableList, List<Analysis> analysisUpdateList,
            ArrayList<Result> resultUpdateList, List<AnalysisItem> resultItemList, ArrayList<Sample> sampleUpdateList,
            ArrayList<Note> noteUpdateList, IResultSaveService resultSaveService, List<IResultUpdate> updaters,
            String sysUserId) {
        java.util.Set<String> analysisIds = new java.util.HashSet<>();
        analysisUpdateList.forEach(analysis -> analysisIds.add(analysis.getId()));
        resultItemList.forEach(item -> analysisIds.add(item.getAnalysisId()));
        resultUpdateList.forEach(result -> analysisIds.add(result.getAnalysis().getId()));
        if (deletableList != null)
            deletableList.forEach(result -> analysisIds.add(result.getAnalysis().getId()));
        if (analysisIds.stream().anyMatch(alternateOrderFlowService::isAnalysisValidationBlocked)) {
            throw new AccessDeniedException("Alternate-flow orders do not enter validation");
        }
        if (deletableList != null && !deletableList.isEmpty()) {
            ResultSaveService.removeDeletedResultsInTransaction(deletableList, sysUserId);
        }

        applyValidationDates(analysisUpdateList, resultItemList);

        synchronizeApprovals(analysisUpdateList, sysUserId);

        // update analysis
        for (Analysis analysis : analysisUpdateList) {
            analysisService.update(analysis);
        }

        for (Result resultUpdate : resultUpdateList) {
            if (resultUpdate.getId() != null) {
                resultService.update(resultUpdate);
            } else {
                LogEvent.logWarn(this.getClass().getSimpleName(), "persistdata",
                        "validating a result that doesn't exist yet. Creating result.");
                String id = resultService.insert(resultUpdate);
                LogEvent.logWarn(this.getClass().getSimpleName(), "persistdata",
                        "Result with id: " + id + " created while validating");
            }
        }

        sendFinalValidationNotifications(analysisUpdateList, resultUpdateList);

        checkIfSamplesFinished(resultItemList, sampleUpdateList);

        // update finished samples
        for (Sample sample : sampleUpdateList) {
            sampleService.update(sample);
        }

        // create or update notes
        for (Note note : noteUpdateList) {
            if (note != null) {
                if (note.getId() == null) {
                    if (!noteService.duplicateNoteExists(note)) {
                        noteService.insert(note);
                    }
                } else {
                    noteService.update(note);
                }
            }
        }

        for (IResultUpdate updater : updaters) {
            updater.transactionalUpdate(resultSaveService);
        }
    }

    void synchronizeApprovals(List<Analysis> analyses, String actorId) {
        String finalized = statusService.getStatusID(AnalysisStatus.Finalized);
        String rejected = statusService.getStatusID(AnalysisStatus.BiologistRejected);
        for (Analysis analysis : analyses) {
            if (finalized != null && finalized.equals(analysis.getStatusId())) {
                approvalService.clearApprovals(analysis.getId(), actorId, "REVALIDATION");
                approvalService.registerApprovalAndGetCount(analysis.getId(), actorId);
            } else if (rejected != null && rejected.equals(analysis.getStatusId())) {
                approvalService.clearApprovals(analysis.getId(), actorId, "REJECTION");
            }
        }
    }

    void applyValidationDates(List<Analysis> analysisUpdateList, List<AnalysisItem> resultItemList) {
        for (Analysis analysis : analysisUpdateList) {
            for (AnalysisItem analysisItem : resultItemList) {
                if (!analysis.getId().equals(analysisItem.getAnalysisId())) {
                    continue;
                }

                if (analysisItem.getValidationDate() == null || analysisItem.getValidationDate().isBlank()) {
                    break;
                }

                analysis.setValidationDate(Date.valueOf(LocalDate.parse(analysisItem.getValidationDate())));
                break;
            }
        }
    }

    private void sendFinalValidationNotifications(List<Analysis> analysisUpdateList, List<Result> resultUpdateList) {
        Set<String> finalizedAnalysisIds = new LinkedHashSet<>();

        for (Analysis analysis : analysisUpdateList) {
            if (analysis.getStatusId()
                    .equals(SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.Finalized))) {
                finalizedAnalysisIds.add(analysis.getId());
            }
        }

        for (String analysisId : finalizedAnalysisIds) {
            Result notificationResult = findNotificationResultForAnalysis(analysisId, resultUpdateList);
            if (notificationResult == null) {
                continue;
            }
            try {
                testNotificationService.createAndSendNotificationsToConfiguredSources(
                        NotificationNature.RESULT_VALIDATION, notificationResult);
            } catch (RuntimeException e) {
                LogEvent.logError(e);
            }
        }
    }

    private Result findNotificationResultForAnalysis(String analysisId, List<Result> resultUpdateList) {
        for (Result result : resultUpdateList) {
            if (result.getAnalysis() != null && analysisId.equals(result.getAnalysis().getId())) {
                return result;
            }
        }

        Analysis analysis = analysisService.getAnalysisById(analysisId);
        if (analysis == null) {
            return null;
        }

        List<Result> persistedResults = resultService.getResultsByAnalysis(analysis);
        return persistedResults == null || persistedResults.isEmpty() ? null : persistedResults.get(0);
    }

    private void checkIfSamplesFinished(List<AnalysisItem> resultItemList, List<Sample> sampleUpdateList) {
        String currentSampleId = "";
        boolean sampleFinished = true;
        List<Integer> sampleFinishedStatus = getSampleFinishedStatuses();

        for (AnalysisItem analysisItem : resultItemList) {
            String analysisSampleId = sampleService.getSampleByAccessionNumber(analysisItem.getAccessionNumber())
                    .getId();
            if (!analysisSampleId.equals(currentSampleId)) {

                currentSampleId = analysisSampleId;

                List<Analysis> analysisList = analysisService.getCurrentAnalysesBySampleId(currentSampleId);

                for (Analysis analysis : analysisList) {
                    if (!sampleFinishedStatus.contains(Integer.parseInt(analysis.getStatusId()))) {
                        sampleFinished = false;
                        break;
                    }
                }

                if (sampleFinished) {
                    Sample sample = sampleService.get(currentSampleId);
                    sample.setStatusId(SpringContext.getBean(IStatusService.class).getStatusID(OrderStatus.Finished));
                    sampleUpdateList.add(sample);
                }

                sampleFinished = true;
            }
        }
    }

    private List<Integer> getSampleFinishedStatuses() {
        ArrayList<Integer> sampleFinishedStatus = new ArrayList<>();
        sampleFinishedStatus.add(
                Integer.parseInt(SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.Finalized)));
        sampleFinishedStatus.add(
                Integer.parseInt(SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.Canceled)));
        sampleFinishedStatus.add(Integer.parseInt(
                SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.NonConforming_depricated)));
        return sampleFinishedStatus;
    }
}
