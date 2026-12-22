package org.openelisglobal.sample.service;

import static org.openelisglobal.orderadditionalfield.service.OrderAdditionalFieldServiceImpl.fixedConditionValues;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.validator.GenericValidator;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.formfields.FormFields;
import org.openelisglobal.common.formfields.FormFields.Field;
import org.openelisglobal.common.services.DisplayListService;
import org.openelisglobal.common.services.DisplayListService.ListType;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.RequesterService;
import org.openelisglobal.common.services.SampleAddService;
import org.openelisglobal.common.services.SampleAddService.SampleTestCollection;
import org.openelisglobal.common.services.SampleOrderService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.services.StatusService.SampleStatus;
import org.openelisglobal.common.services.TableIdService;
import org.openelisglobal.common.services.registration.ResultUpdateRegister;
import org.openelisglobal.common.services.registration.interfaces.IResultUpdate;
import org.openelisglobal.common.util.DateUtil;
import org.openelisglobal.common.util.IdValuePair;
import org.openelisglobal.dataexchange.orderresult.OrderResponseWorker.Event;
import org.openelisglobal.note.service.NoteService;
import org.openelisglobal.note.service.NoteServiceImpl.NoteType;
import org.openelisglobal.note.valueholder.Note;
import org.openelisglobal.observationhistory.service.ObservationHistoryService;
import org.openelisglobal.observationhistory.valueholder.ObservationHistory;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowPolicy;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowService;
import org.openelisglobal.orderadditionalfield.service.OrderAdditionalFieldService;
import org.openelisglobal.organization.service.OrganizationService;
import org.openelisglobal.organization.valueholder.Organization;
import org.openelisglobal.panel.valueholder.Panel;
import org.openelisglobal.patient.valueholder.Patient;
import org.openelisglobal.person.service.PersonService;
import org.openelisglobal.provider.service.ProviderService;
import org.openelisglobal.requester.service.SampleRequesterService;
import org.openelisglobal.requester.valueholder.SampleRequester;
import org.openelisglobal.result.action.util.ResultSet;
import org.openelisglobal.result.action.util.ResultsUpdateDataSet;
import org.openelisglobal.result.service.ResultService;
import org.openelisglobal.result.valueholder.Result;
import org.openelisglobal.sample.bean.SampleEditItem;
import org.openelisglobal.sample.bean.SampleTypeAdditionalFieldPayload;
import org.openelisglobal.sample.form.SampleEditForm;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.samplehuman.service.SampleHumanService;
import org.openelisglobal.samplehuman.valueholder.SampleHuman;
import org.openelisglobal.sampleitem.service.SampleItemService;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.spring.util.SpringContext;
import org.openelisglobal.storage.service.SampleStorageService;
import org.openelisglobal.test.service.TestSectionService;
import org.openelisglobal.test.service.TestService;
import org.openelisglobal.test.valueholder.Test;
import org.openelisglobal.test.valueholder.TestSection;
import org.openelisglobal.typeofsample.service.TypeOfSampleTestService;
import org.openelisglobal.unitofmeasure.service.UnitOfMeasureService;
import org.openelisglobal.unitofmeasure.valueholder.UnitOfMeasure;
import org.openelisglobal.userrole.service.UserRoleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SampleEditServiceImpl implements SampleEditService {

    private static final Logger logger = LoggerFactory.getLogger(SampleEditServiceImpl.class);

    private static final String DEFAULT_ANALYSIS_TYPE = "MANUAL";
    private static final String CANCELED_TEST_STATUS_ID;
    private static final String CANCELED_SAMPLE_STATUS_ID;
    private final String SAMPLE_SUBJECT = "Sample Note";

    static {
        CANCELED_TEST_STATUS_ID = SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.Canceled);
        CANCELED_SAMPLE_STATUS_ID = SpringContext.getBean(IStatusService.class).getStatusID(SampleStatus.Canceled);
    }

    @Autowired
    private SampleItemService sampleItemService;
    @Autowired
    private SampleService sampleService;
    @Autowired
    private TestService testService;
    @Autowired
    private ObservationHistoryService observationService;
    @Autowired
    private TestSectionService testSectionService;
    @Autowired
    private PersonService personService;
    @Autowired
    private ProviderService providerService;
    @Autowired
    private SampleRequesterService sampleRequesterService;
    @Autowired
    private OrganizationService organizationService;
    // @Autowired
    // private OrganizationOrganizationTypeService orgOrgTypeService;
    @Autowired
    private AnalysisService analysisService;
    @Autowired
    TypeOfSampleTestService typeOfSampleTestService;
    @Autowired
    ResultService resultService;
    @Autowired
    SampleHumanService sampleHumanService;
    @Autowired
    UserRoleService userRoleService;
    @Autowired
    NoteService noteService;
    @Autowired
    private SampleStorageService sampleStorageService;
    @Autowired
    private SampleTypeAdditionalFieldService sampleTypeAdditionalFieldService;
    @Autowired
    private OrderAdditionalFieldService orderAdditionalFieldService;
    @Autowired
    private AlternateOrderFlowService alternateOrderFlowService;
    @Autowired
    private UnitOfMeasureService unitOfMeasureService;
    @Autowired
    private SampleCugService sampleCugService;

    @Autowired
    private OrderAuthorizationService orderAuthorizationService;
    @Autowired
    private OrderTestRemovalService orderTestRemovalService;
    private List<String> analysisList = new ArrayList<>();

    @Transactional
    @Override
    public void editSample(SampleEditForm form, HttpServletRequest request, Sample updatedSample, boolean sampleChanged,
            String sysUserId) {

        if (updatedSample == null) {
            updatedSample = sampleService.getSampleByAccessionNumber(form.getAccessionNumber());
        }
        Patient patient = sampleService.getPatient(updatedSample);
        if (patient != null) {
            sampleCugService.lockPatientAndCheckPrefix(patient.getId(), null);
        }

        List<SampleEditItem> existingTests = form.getExistingTests() != null ? form.getExistingTests()
                : new ArrayList<>();
        Set<String> removedSampleItemIds = new HashSet<>();
        if (form.getRemovedSampleItemIds() != null) {
            removedSampleItemIds.addAll(form.getRemovedSampleItemIds());
        }
        existingTests.stream().filter(SampleEditItem::isRemoveSample).map(SampleEditItem::getSampleItemId)
                .forEach(removedSampleItemIds::add);
        List<Analysis> cancelAnalysisList = createRemoveList(existingTests, updatedSample);
        List<SampleItem> cancelSampleItemList = createCancelSampleList(removedSampleItemIds, updatedSample,
                cancelAnalysisList, sysUserId);
        if (!cancelAnalysisList.isEmpty() || !cancelSampleItemList.isEmpty())
            org.openelisglobal.recordlifecycle.service.CancellationReason.require(form.getCancellationReason());
        orderTestRemovalService.validateRemoval(cancelAnalysisList);
        for (Analysis analysis : cancelAnalysisList) {
            analysis.setCancellationReason(form.getCancellationReason());
            analysis.setStatusId(CANCELED_TEST_STATUS_ID);
            analysis.setSysUserId(sysUserId);
        }
        for (SampleItem item : cancelSampleItemList) {
            item.setCancellationReason(form.getCancellationReason());
            item.setStatusId(CANCELED_SAMPLE_STATUS_ID);
            item.setVoided(true);
            item.setSysUserId(sysUserId);
        }
        List<SampleItem> updateSampleItemList = createSampleItemUpdateList(
                existingTests.stream().filter(row -> !removedSampleItemIds.contains(row.getSampleItemId())).toList(),
                sysUserId);
        List<Analysis> addAnalysisList = new ArrayList<>();

        List<IResultUpdate> updaters = ResultUpdateRegister.getRegisteredUpdaters();
        ResultsUpdateDataSet actionDataSet = new ResultsUpdateDataSet(sysUserId);

        // Resolve the workflow from the effective values in this transaction. An
        // explicit unchecked value must override the previously stored trigger.
        orderAdditionalFieldService.validateAndPersistSampleValues(updatedSample.getId(),
                form.getSampleOrderItems() == null ? null : form.getSampleOrderItems().getAdditionalFieldValues(),
                form.getSampleOrderItems() == null ? null : form.getSampleOrderItems().getAdditionalFieldFiles(),
                sysUserId, null, fixedConditionValues(form.getSampleOrderItems(), null));
        boolean alternateOrderFlow = alternateOrderFlowService.isAlternateOrderFlow(updatedSample.getId());
        List<SampleEditItem> selectedTests = form.getPossibleTests() != null ? form.getPossibleTests()
                : new ArrayList<>();
        addAnalysisList = createAddAanlysisList(
                selectedTests.stream().filter(selection -> !removedSampleItemIds.contains(selection.getSampleItemId()))
                        .filter(selection -> AlternateOrderFlowPolicy.allowsProcessing(alternateOrderFlow,
                                testService.get(selection.getTestId())))
                        .collect(java.util.stream.Collectors.toList()),
                sysUserId);
        updatedSample.setPriority(form.getSampleOrderItems().getPriority());
        String receivedDateForDisplay = updatedSample.getReceivedDateForDisplay();
        String collectionDateFromRecieveDate = null;
        boolean useReceiveDateForCollectionDate = !FormFields.getInstance().useField(Field.CollectionDate);

        if (useReceiveDateForCollectionDate) {
            collectionDateFromRecieveDate = receivedDateForDisplay + " 00:00:00";
        }

        SampleAddService sampleAddService = new SampleAddService(form.getSampleXML(), sysUserId, updatedSample,
                collectionDateFromRecieveDate);
        List<SampleTestCollection> addedSamples = createAddSampleList(form, sampleAddService);

        SampleOrderService sampleOrderService = new SampleOrderService(form.getSampleOrderItems());
        sampleOrderService.setSample(updatedSample);
        SampleOrderService.SampleOrderPersistenceArtifacts orderArtifacts = sampleOrderService
                .getPersistenceArtifacts(updatedSample, sysUserId);

        if (orderArtifacts.getSample() != null) {
            sampleChanged = true;
            updatedSample = orderArtifacts.getSample();
        }
        // Release removed codes before assigning new samples in the same transaction.
        // A failed save rolls back both the removal and the release.
        for (SampleItem sampleItem : cancelSampleItemList) {
            sampleCugService.releaseRemovedSampleCug(sampleItem, patient.getId(), sysUserId);
            sampleItemService.update(sampleItem);
        }
        sampleCugService.assignMissingCugCodes(addedSamples, patient == null ? null : patient.getId(), sysUserId,
                updatedSample.getId());
        persistProviderData(orderArtifacts);
        SampleHuman sampleHuman = new SampleHuman();
        sampleHuman.setSampleId(updatedSample.getId());
        SampleHuman existingSampleHuman = sampleHumanService.getDataBySample(sampleHuman);
        existingSampleHuman.setSysUserId(sysUserId);
        existingSampleHuman.setSampleId(updatedSample.getId());
        existingSampleHuman.setPatientId(patient.getId());
        if (orderArtifacts.getProvider() != null) {
            existingSampleHuman.setProviderId(orderArtifacts.getProvider().getId());
        }
        sampleHumanService.update(existingSampleHuman);

        for (SampleItem sampleItem : updateSampleItemList) {
            sampleItemService.update(sampleItem);
        }

        List<String> analysisIds = new ArrayList<>();
        for (Analysis analysis : cancelAnalysisList) {
            analysisService.update(analysis);
            addExternalResultsToDeleteList(analysis, patient, updatedSample, actionDataSet);
            analysisIds.add(analysis.getId());
        }

        for (IResultUpdate updater : updaters) {
            updater.postTransactionalCommitUpdate(actionDataSet);
        }

        for (Analysis analysis : addAnalysisList) {
            String analysisId = analysis.getId();
            if (analysisId == null) {
                analysisId = analysisService.insert(analysis);
            } else {
                analysisService.update(analysis);
            }
            analysisIds.add(analysisId);
        }

        if (sampleChanged) {
            sampleService.update(updatedSample);
        }

        // seems like this is unused
        /*
         * if (paymentObservation != null) {
         * paymentObservation.setPatientId(patient.getId());
         * observationDAO.insertOrUpdateData(paymentObservation); }
         */

        Map<String, List<SampleTypeAdditionalFieldPayload>> activeFieldCacheBySampleType = sampleTypeAdditionalFieldService
                .getActiveFieldsForSampleTypes(addedSamples.stream()
                        .map(sampleTest -> sampleTest.item != null && sampleTest.item.getTypeOfSample() != null
                                ? sampleTest.item.getTypeOfSample().getId()
                                : null)
                        .filter(Objects::nonNull).distinct().collect(Collectors.toList()));

        for (SampleTestCollection sampleTestCollection : addedSamples) {
            String sampleId = sampleItemService.insert(sampleTestCollection.item);
            sampleTypeAdditionalFieldService.validateAndPersistSampleItemValues(
                    sampleTestCollection.item.getTypeOfSample().getId(), sampleId,
                    sampleTestCollection.additionalFieldValues, sysUserId, activeFieldCacheBySampleType);
            SampleItem savedItem = sampleItemService.get(sampleId);
            if (savedItem.isRejected()) {
                String rejectReasonId = savedItem.getRejectReasonId();
                String currentUserId = savedItem.getSysUserId();
                for (IdValuePair rejectReason : DisplayListService.getInstance().getList(ListType.REJECTION_REASONS)) {
                    if (rejectReasonId.equals(rejectReason.getId())) {
                        Note note = noteService.createSavableNote(savedItem, NoteType.REJECTION_REASON,
                                rejectReason.getValue(), SAMPLE_SUBJECT, currentUserId);
                        noteService.insert(note);
                        break;
                    }
                }
            }

            for (Test test : sampleTestCollection.tests) {
                test = testService.get(test.getId());
                if (!AlternateOrderFlowPolicy.allowsProcessing(alternateOrderFlow, test)) {
                    continue;
                }

                Analysis analysis = populateAnalysis(sampleTestCollection, test,
                        sampleTestCollection.testIdToUserSectionMap.get(test.getId()), sampleAddService);
                String analysisId = analysisService.insert(analysis);
                analysisIds.add(analysisId);
            }

            if (sampleTestCollection.initialSampleConditionIdList != null) {
                for (ObservationHistory observation : sampleTestCollection.initialSampleConditionIdList) {
                    observation.setPatientId(patient.getId());
                    observation.setSampleItemId(sampleTestCollection.item.getId());
                    observation.setSampleId(sampleTestCollection.item.getSample().getId());
                    observation.setSysUserId(sysUserId);
                    observationService.insert(observation);
                }
            }

            if (sampleTestCollection.sampleNature != null) {
                sampleTestCollection.sampleNature.setPatientId(patient.getId());
                sampleTestCollection.sampleNature.setSampleItemId(sampleTestCollection.item.getId());
                sampleTestCollection.sampleNature.setSampleId(sampleTestCollection.item.getSample().getId());
                sampleTestCollection.sampleNature.setSysUserId(sysUserId);
                observationService.insert(sampleTestCollection.sampleNature);
            }
        }

        for (ObservationHistory observation : orderArtifacts.getObservations()) {
            observationService.save(observation);
        }

        if (orderArtifacts.getSamplePersonRequester() != null) {
            SampleRequester samplePersonRequester = orderArtifacts.getSamplePersonRequester();
            samplePersonRequester.setRequesterId(orderArtifacts.getProviderPerson().getId());
            sampleRequesterService.save(samplePersonRequester);
        }

        if (orderArtifacts.getProviderOrganization() != null) {
            boolean link = orderArtifacts.getProviderOrganization().getId() == null;
            organizationService.save(orderArtifacts.getProviderOrganization());
            if (link) {
                organizationService.linkOrganizationAndType(orderArtifacts.getProviderOrganization(),
                        RequesterService.REFERRAL_ORG_TYPE_ID);
            }
        }

        if (orderArtifacts.getProviderDepartmentOrganization() != null) {
            boolean link = true;
            String orgTypeId = TableIdService.getInstance().REFERRING_ORG_DEPARTMENT_TYPE_ID;
            Organization org = orderArtifacts.getProviderDepartmentOrganization();
            if (org.getOrganizationTypes() != null) {
                if (org.getOrganizationTypes().stream().anyMatch(e -> e.getId().equals(orgTypeId))) {
                    link = false;
                }
            }
            organizationService.save(orderArtifacts.getProviderDepartmentOrganization());
            if (link) {
                organizationService.linkOrganizationAndType(orderArtifacts.getProviderDepartmentOrganization(),
                        orgTypeId);
            }
        }

        if (orderArtifacts.getSampleOrganizationRequester() != null) {
            if (orderArtifacts.getProviderOrganization() != null) {
                orderArtifacts.getSampleOrganizationRequester()
                        .setRequesterId(orderArtifacts.getProviderOrganization().getId());
            }
            sampleRequesterService.save(orderArtifacts.getSampleOrganizationRequester());
        }

        if (orderArtifacts.getSampleOrganizationDepartRequester() != null) {
            if (orderArtifacts.getProviderDepartmentOrganization() != null) {
                orderArtifacts.getSampleOrganizationDepartRequester()
                        .setRequesterId(orderArtifacts.getProviderDepartmentOrganization().getId());
            }
            sampleRequesterService.save(orderArtifacts.getSampleOrganizationDepartRequester());
        }

        if (orderArtifacts.getDeletableSampleOrganizationRequester() != null) {
            sampleRequesterService.delete(orderArtifacts.getDeletableSampleOrganizationRequester());
        }

        persistSampleStorageLocation(addedSamples);

        request.getSession().setAttribute("lastAccessionNumber", updatedSample.getAccessionNumber());
        request.getSession().setAttribute("lastPatientId", patient.getId());

        analysisList = analysisIds;
    }

    private void addExternalResultsToDeleteList(Analysis analysis, Patient patient, Sample updatedSample,
            ResultsUpdateDataSet actionDataSet) {
        List<ResultSet> deletedResults = new ArrayList<>();
        if (!GenericValidator.isBlankOrNull(analysis.getSampleItem().getSample().getReferringId())) {
            List<Result> results = resultService.getResultsByAnalysis(analysis);
            if (results.size() == 0) {
                Result result = createCancelResult(analysis);
                results.add(result);
            }
            for (Result result : results) {
                result.setResultEvent(Event.TESTING_NOT_DONE);

                deletedResults.add(new ResultSet(result, null, null, patient, updatedSample, null, false));
            }
        }
        actionDataSet.setModifiedResults(deletedResults);
    }

    private Result createCancelResult(Analysis analysis) {
        Result result = new Result();
        result.setAnalysis(analysis);
        result.setMinNormal((double) 0);
        result.setMaxNormal((double) 0);
        result.setValue("cancel");
        return result;
    }

    private List<SampleItem> createSampleItemUpdateList(List<SampleEditItem> existingTests, String sysUserId) {
        List<SampleItem> modifyList = new ArrayList<>();
        Set<String> processedSampleItemIds = new HashSet<>();

        for (SampleEditItem editItem : existingTests) {
            if (editItem.isSampleItemChanged() && !GenericValidator.isBlankOrNull(editItem.getSampleItemId())
                    && processedSampleItemIds.add(editItem.getSampleItemId())) {
                SampleItem sampleItem = sampleItemService.get(editItem.getSampleItemId());
                if (sampleItem != null) {
                    String collectionTime = editItem.getCollectionDate();
                    if (GenericValidator.isBlankOrNull(collectionTime)) {
                        sampleItem.setCollectionDate(null);
                    } else {
                        collectionTime += " " + (GenericValidator.isBlankOrNull(editItem.getCollectionTime()) ? "00:00"
                                : editItem.getCollectionTime());
                        sampleItem.setCollectionDate(DateUtil.convertStringDateToTimestamp(collectionTime));
                    }

                    sampleItem.setCollector(
                            GenericValidator.isBlankOrNull(editItem.getCollector()) ? null : editItem.getCollector());

                    if (GenericValidator.isBlankOrNull(editItem.getQuantity())) {
                        sampleItem.setQuantity(null);
                    } else {
                        try {
                            sampleItem.setQuantity(Double.valueOf(editItem.getQuantity()));
                        } catch (NumberFormatException e) {
                            logger.warn("Invalid quantity '{}' for sample item {}", editItem.getQuantity(),
                                    sampleItem.getId());
                        }
                    }

                    if (GenericValidator.isBlankOrNull(editItem.getUnitOfMeasureId())) {
                        sampleItem.setUnitOfMeasure(null);
                    } else {
                        UnitOfMeasure unitOfMeasure = unitOfMeasureService
                                .getUnitOfMeasureById(editItem.getUnitOfMeasureId());
                        sampleItem.setUnitOfMeasure(unitOfMeasure);
                    }

                    sampleItem.setSysUserId(sysUserId);
                    modifyList.add(sampleItem);

                    sampleTypeAdditionalFieldService.validateAndPersistSampleItemValues(sampleItem.getTypeOfSampleId(),
                            sampleItem.getId(), editItem.getAdditionalFieldValues(), sysUserId, null);
                }
            }
        }

        return modifyList;
    }

    private Analysis populateAnalysis(SampleTestCollection sampleTestCollection, Test test,
            String userSelectedTestSection, SampleAddService sampleAddService) {
        java.sql.Date collectionDateTime = DateUtil.convertStringDateTimeToSqlDate(sampleTestCollection.collectionDate);
        TestSection testSection = test.getTestSection();
        if (!GenericValidator.isBlankOrNull(userSelectedTestSection)) {
            testSection = testSectionService.get(userSelectedTestSection); // change
        }

        Panel panel = sampleAddService.getPanelForTest(test);

        Analysis analysis = new Analysis();
        analysis.setTest(test);
        analysis.setIsReportable(test.getIsReportable());
        analysis.setAnalysisType(DEFAULT_ANALYSIS_TYPE);
        analysis.setSampleItem(sampleTestCollection.item);
        analysis.setSysUserId(sampleTestCollection.item.getSysUserId());
        analysis.setRevision("0");
        analysis.setStartedDate(collectionDateTime == null ? DateUtil.getNowAsSqlDate() : collectionDateTime);
        if (sampleTestCollection.item.isRejected()) {
            analysis.setStatusId(
                    SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.SampleRejected));
        } else {
            analysis.setStatusId(SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.NotStarted));
        }
        analysis.setTestSection(testSection);
        analysis.setPanel(panel);
        return analysis;
    }

    private List<SampleTestCollection> createAddSampleList(SampleEditForm form, SampleAddService sampleAddService) {

        String maxAccessionNumber = form.getMaxAccessionNumber();
        if (!GenericValidator.isBlankOrNull(maxAccessionNumber)) {
            sampleAddService.setInitialSampleItemOrderValue(Integer.parseInt(maxAccessionNumber.split("-")[1]));
        }

        return sampleAddService.createSampleTestCollection();
    }

    private List<SampleItem> createCancelSampleList(Set<String> sampleItemIds, Sample sample,
            List<Analysis> cancelAnalysisList, String sysUserId) {
        List<SampleItem> cancelList = new ArrayList<>();
        if (!sampleItemIds.isEmpty() && !orderAuthorizationService.hasPermission(sysUserId, "cancel")) {
            throw new AccessDeniedException("The user does not have permission to remove samples");
        }
        for (String id : sampleItemIds) {
            SampleItem item = sampleItemService.get(id);
            if (item == null || item.getSample() == null || !sample.getId().equals(item.getSample().getId())) {
                throw new AccessDeniedException("The sample item does not belong to this order");
            }
            List<Analysis> analyses = analysisService.getAnalysesBySampleItemsExcludingByStatusIds(item,
                    Set.of(Integer.valueOf(CANCELED_TEST_STATUS_ID)));
            if (!orderAuthorizationService.canAccessAllTests(sysUserId,
                    analyses.stream().map(analysis -> analysis.getTest().getId()).toList(), "cancel")) {
                throw new AccessDeniedException("The user cannot remove tests from these laboratory units");
            }
            for (Analysis analysis : analyses) {
                if (!cancelAnalysisListContainsId(analysis.getId(), cancelAnalysisList)) {
                    cancelAnalysisList.add(analysis);
                }
            }
            cancelList.add(item);
        }

        return cancelList;
    }

    private List<Analysis> createAddAanlysisList(List<SampleEditItem> tests, String sysUserId) {
        List<Analysis> addAnalysisList = new ArrayList<>();

        for (SampleEditItem sampleEditItem : tests) {
            if (sampleEditItem.isAdd()) {

                Analysis analysis = newOrExistingCanceledAnalysis(sampleEditItem);

                if (analysis.getId() == null) {
                    SampleItem sampleItem = sampleItemService.get(sampleEditItem.getSampleItemId());
                    analysis.setSampleItem(sampleItem);

                    Test test = testService.get(sampleEditItem.getTestId());

                    analysis.setTest(test);
                    analysis.setRevision("0");
                    analysis.setTestSection(test.getTestSection());
                    analysis.setEnteredDate(DateUtil.getNowAsTimestamp());
                    analysis.setIsReportable(test.getIsReportable());
                    analysis.setAnalysisType("MANUAL");
                    analysis.setStartedDate(DateUtil.getNowAsSqlDate());
                }

                analysis.setStatusId(
                        SpringContext.getBean(IStatusService.class).getStatusID(AnalysisStatus.NotStarted));
                analysis.setSysUserId(sysUserId);

                addAnalysisList.add(analysis);
            }
        }

        return addAnalysisList;
    }

    private Analysis newOrExistingCanceledAnalysis(SampleEditItem sampleEditItem) {
        List<Analysis> canceledAnalysis = analysisService
                .getAnalysesBySampleItemIdAndStatusId(sampleEditItem.getSampleItemId(), CANCELED_TEST_STATUS_ID);

        for (Analysis analysis : canceledAnalysis) {
            if (sampleEditItem.getTestId().equals(analysis.getTest().getId())) {
                return analysis;
            }
        }

        return new Analysis();
    }

    private List<Analysis> createRemoveList(List<SampleEditItem> tests, Sample sample) {
        List<Analysis> removeAnalysisList = new ArrayList<>();

        for (SampleEditItem sampleEditItem : tests) {
            if (sampleEditItem.isCanceled()) {
                Analysis analysis = getCancelableAnalysis(sampleEditItem, sample);
                removeAnalysisList.add(analysis);
            }
        }

        return removeAnalysisList;
    }

    private Analysis getCancelableAnalysis(SampleEditItem sampleEditItem, Sample sample) {
        Analysis analysis = analysisService.get(sampleEditItem.getAnalysisId());
        if (analysis == null || analysis.getSampleItem() == null || analysis.getSampleItem().getSample() == null
                || !sample.getId().equals(analysis.getSampleItem().getSample().getId())
                || !analysis.getSampleItem().getId().equals(sampleEditItem.getSampleItemId())
                || analysis.getTest() == null || !analysis.getTest().getId().equals(sampleEditItem.getTestId())) {
            throw new AccessDeniedException("The test does not belong to this sample and order");
        }
        return analysis;
    }

    private boolean cancelAnalysisListContainsId(String analysisId, List<Analysis> cancelAnalysisList) {

        for (Analysis analysis : cancelAnalysisList) {
            if (analysisId.equals(analysis.getId())) {
                return true;
            }
        }

        return false;
    }

    private void persistProviderData(SampleOrderService.SampleOrderPersistenceArtifacts orderArtifacts) {
        if (orderArtifacts.getProviderPerson() != null && orderArtifacts.getProvider() != null) {

            personService.save(orderArtifacts.getProviderPerson());
            orderArtifacts.getProvider().setPerson(orderArtifacts.getProviderPerson());

            providerService.save(orderArtifacts.getProvider());
        }
    }

    private void persistSampleStorageLocation(List<SampleTestCollection> addedSamples) {
        for (SampleTestCollection sampleTestCollection : addedSamples) {
            // Check if storage location was specified for this sample item
            String storageLocationId = sampleTestCollection.storageLocationId;
            String storageLocationType = sampleTestCollection.storageLocationType;
            String storagePositionCoordinate = sampleTestCollection.storagePositionCoordinate;

            // Skip if no storage location specified
            if (storageLocationId == null || storageLocationId.trim().isEmpty() || storageLocationType == null
                    || storageLocationType.trim().isEmpty()) {
                continue;
            }

            SampleItem sampleItem = sampleTestCollection.item;
            if (sampleItem == null || sampleItem.getId() == null) {
                logger.warn("Cannot assign storage location - SampleItem not persisted yet");
                continue;
            }

            try {
                String sampleItemId = sampleItem.getId();

                logger.info("Assigning storage location for SampleItem {}: locationId={}, locationType={}",
                        sampleItemId, storageLocationId, storageLocationType);

                sampleStorageService.assignSampleItemWithLocation(sampleItemId, storageLocationId, storageLocationType,
                        storagePositionCoordinate, "Auto-assigned on order creation");

                logger.info("Successfully assigned storage location for SampleItem {}", sampleItemId);

            } catch (Exception e) {
                // Log error but don't fail the entire order creation
                logger.error("Failed to assign storage location for SampleItem {}: {}", sampleItem.getId(),
                        e.getMessage(), e);
            }
        }
    }

    @Override
    public List<String> getUpdatedAnalysisList() {
        return analysisList;
    }
}
