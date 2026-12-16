package org.openelisglobal.analysis.service;

import static org.junit.Assert.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.BaseWebContextSensitiveTest;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.openelisglobal.result.action.util.ResultsUpdateDataSet;
import org.openelisglobal.result.controller.rest.LogbookResultsRestController;
import org.openelisglobal.result.service.LogbookResultsPersistService;
import org.openelisglobal.result.service.ResultService;
import org.openelisglobal.sampleitem.service.SampleItemService;
import org.openelisglobal.test.beanItems.TestResultItem;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldOptionPayload;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.service.AdditionalFieldConflictException;
import org.openelisglobal.testadditionalfield.service.TestAdditionalFieldService;
import org.openelisglobal.testadditionalfield.util.FieldVersion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Full persistence and migrations run against BaseTestConfig's disposable
 * PostgreSQL container.
 */
public class AnalysisRepeatEntryIntegrationTest extends BaseWebContextSensitiveTest {
    @Autowired
    private AnalysisService analyses;
    @Autowired
    private AnalysisRepeatService repeats;
    @Autowired
    private SampleItemService samples;
    @Autowired
    private ResultService results;
    @Autowired
    private TestAdditionalFieldService fields;
    @Autowired
    private IStatusService statuses;
    @Autowired
    private LogbookResultsPersistService persistence;
    @Autowired
    private org.openelisglobal.resultvalidation.service.ResultValidationService validation;
    @Autowired
    private org.openelisglobal.sample.service.SampleService orders;
    private org.openelisglobal.common.rest.provider.PatientDashBoardProvider dashboard;
    private LogbookResultsRestController controller;
    private Object previousCd4ScriptletId;

    @org.junit.After
    public void restoreReflexCache() {
        ReflectionTestUtils.setField(org.openelisglobal.testreflex.action.util.TestReflexUtil.class, "CD4_SCRIPTLET_ID",
                previousCd4ScriptletId);
    }

    @Before
    public void setup() throws Exception {
        executeDataSetWithStateManagement("testdata/logbook-db.xml");
        var request = new MockHttpServletRequest();
        var actor = new UserSessionData();
        actor.setSytemUserId(1);
        actor.setLoginName("admin");
        request.getSession().setAttribute(IActionConstants.USER_SESSION_DATA, actor);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        controller = new LogbookResultsRestController(
                webApplicationContext.getBean(org.openelisglobal.referral.service.ReferralTypeService.class));
        // The test context intentionally omits the WebSocket notification DAO.
        // Wire real persistence collaborators; transport notifications are outside this
        // transaction test.
        for (Class<?> type = controller.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (field.isAnnotationPresent(Autowired.class)) {
                    Object dependency = field.getType() == jakarta.servlet.http.HttpServletRequest.class ? request
                            : field.getType() == org.openelisglobal.notifications.dao.NotificationDAO.class
                                    ? org.mockito.Mockito.mock(field.getType())
                                    : webApplicationContext.getBean(field.getType());
                    ReflectionTestUtils.setField(controller, field.getName(), dependency);
                }
            }
        }
        previousCd4ScriptletId = ReflectionTestUtils
                .getField(org.openelisglobal.testreflex.action.util.TestReflexUtil.class, "CD4_SCRIPTLET_ID");
        ReflectionTestUtils.setField(org.openelisglobal.testreflex.action.util.TestReflexUtil.class, "CD4_SCRIPTLET_ID",
                "1");
        ReflectionTestUtils.setField(controller, "request", request);
        executeDataSetWithStateManagement("testdata/repeat-entry-db.xml", false);
        // DBUnit imports explicit IDs; advance generated IDs in the disposable
        // database.
        for (String table : List.of("analysis", "result", "note")) {
            jdbcTemplate.execute("SELECT setval('" + table + "_seq', (SELECT (COALESCE(MAX(id), 0) + 1)::bigint FROM "
                    + table + "), false)");
        }
        dashboard = new org.openelisglobal.common.rest.provider.PatientDashBoardProvider();
        webApplicationContext.getAutowireCapableBeanFactory().autowireBean(dashboard);
        var field = new TestAdditionalFieldPayload();
        field.setTestId("1");
        field.setFieldKey("repeat_choice");
        field.setDisplayName("Repeat choice");
        field.setFieldType("SELECT");
        field.setActive(true);
        field.setRequired(true);
        var negative = new TestAdditionalFieldOptionPayload();
        negative.setOptionKey("negative");
        negative.setOptionLabel("Negative");
        negative.setActive(true);
        negative.setSortOrder(1);
        var positive = new TestAdditionalFieldOptionPayload();
        positive.setOptionKey("positive");
        positive.setOptionLabel("Positive");
        positive.setActive(true);
        positive.setSortOrder(2);
        field.setOptions(List.of(negative, positive));
        fields.createField(field, "1");
        fields.validateAndPersistAnalysisValues("1", "1", Map.of("repeat_choice", "negative"), "1", new HashMap<>(),
                false);
    }

    private TestResultItem pending(String choice, String usage) {
        Analysis original = analyses.get("1");
        var item = new TestResultItem();
        item.setAnalysisId("1");
        item.setTestId("1");
        item.setResultType("R");
        item.setAdditionalFieldDefinitions(fields.getFieldsForTest("1", false, true));
        repeats.preparePendingResult(item, original);
        item.setAccessionNumber("S-TEST-001");
        item.setIsModified(true);
        item.setAdditionalFieldValues(new HashMap<>(Map.of("repeat_choice", choice)));
        item.setAdditionalFieldVersions(new HashMap<>(Map.of("repeat_choice", FieldVersion.of(null))));
        item.setResultDisplayConfigJson("{\"active\":false}");
        item.setParentSampleUsageQuantity(usage);
        return item;
    }

    private void save(TestResultItem item) {
        var data = new ResultsUpdateDataSet("1");
        data.filterModifiedItems(List.of(item));
        persistence.prepareAndPersistDataSet(data, List.of(), "1", prepared -> {
            ReflectionTestUtils.invokeMethod(controller, "createResultsFromItems", prepared, false, true, false,
                    "DEFAULT");
            ReflectionTestUtils.invokeMethod(controller, "createAnalysisOnlyUpdates", prepared);
        });
    }

    @Test
    public void savesRepeatAndValidationStateWithoutOverwritingHistoryOrDoubleConsumption() throws Exception {
        assertEquals(Integer.valueOf(1), dashboard.getDasBoardTiles(null, null).getAwaitingResults());
        List<org.openelisglobal.common.rest.provider.bean.homedashboard.OrderDisplayBean> waiting = ReflectionTestUtils
                .invokeMethod(dashboard, "retreiveOrders",
                        org.openelisglobal.common.rest.provider.bean.homedashboard.DashBoardTile.TileType.AWAITING_RESULTS,
                        null, null, null, null);
        assertEquals(1, waiting.size());
        assertEquals("1", waiting.get(0).getId());
        assertTrue(waiting.get(0).isRepeatRequested());
        assertEquals("5415.1", waiting.get(0).getCugCode());
        int sampleCountBefore = samples.getAll().size();
        int readyBefore = dashboard.getDasBoardTiles(null, null).getOrdersReadyForValidation();
        var item = pending("positive", "2");
        save(item);
        assertNotEquals("1", item.getAnalysisId());
        Analysis repeat = analyses.get(item.getAnalysisId());
        assertEquals("1", repeat.getRepeatOfAnalysisId());
        assertEquals("601", repeat.getSampleItem().getId());
        assertEquals("5415.1", repeat.getSampleItem().getCugCode());
        assertEquals("5415.1", analyses.get("1").getSampleItem().getCugCode());
        assertEquals(sampleCountBefore, samples.getAll().size());
        assertEquals(statuses.getStatusID(AnalysisStatus.TechnicalAcceptance), repeat.getStatusId());
        assertEquals(new BigDecimal("2.000"), repeat.getSampleUsedQuantity());
        assertEquals(new BigDecimal("5.000"), analyses.get("1").getSampleUsedQuantity());
        assertEquals(new BigDecimal("3.000"), samples.get("601").getRemainingQuantity());
        assertEquals(Integer.valueOf(0), dashboard.getDasBoardTiles(null, null).getAwaitingResults());
        assertEquals(Integer.valueOf(readyBefore + 1),
                dashboard.getDasBoardTiles(null, null).getOrdersReadyForValidation());
        var definitions = fields.getFieldsForTest("1", false, true);
        assertEquals("negative", fields.getAnalysisValuesForFields("1", definitions).get("repeat_choice"));
        assertEquals("positive", fields.getAnalysisValuesForFields(repeat.getId(), definitions).get("repeat_choice"));
        assertFalse(results.getResultsByAnalysis(analyses.get("1")).isEmpty());
        assertEquals(List.of(repeat.getId()),
                analyses.getAnalysesBySampleItemsExcludingByStatusIds(samples.get("601"), java.util.Set.of()).stream()
                        .map(Analysis::getId).toList());
        assertTrue(analyses.getRevisionHistoryOfAnalysesBySampleAndTest(samples.get("601"), repeat.getTest(), true)
                .stream().anyMatch(a -> a.getId().equals("1")));
        var states = List.of(1, 2, 3, 4, 5, 6, 7, 8);
        var orderStates = List.of(1, 9, 10, 11);
        assertEquals(List.of(repeat.getId()), analyses.getAllAnalysisByTestSectionAndStatus("1", states, false).stream()
                .map(Analysis::getId).toList());
        assertEquals(List.of(repeat.getId()),
                analyses.getPageAnalysisByStatusFromAccession(states, orderStates, "S-TEST-001", "", false, false)
                        .stream().map(Analysis::getId).toList());
        assertEquals(repeat.getId(), analyses.getAnalysisBySampleItemAndTest("601", "1").getId());
        assertEquals(1, analyses.getCountAnalysisByTestSectionAndStatus("1", states));

        var edited = new TestResultItem();
        edited.setAnalysisId(repeat.getId());
        edited.setTestId("1");
        edited.setResultType("R");
        edited.setResult(results.getResultsByAnalysis(repeat).get(0));
        edited.setResultId(results.getResultsByAnalysis(repeat).get(0).getId());
        edited.setAccessionNumber("S-TEST-001");
        edited.setIsModified(true);
        edited.setTestDate(item.getTestDate());
        edited.setParentSampleUsageQuantity("2");
        edited.setAdditionalFieldValues(new HashMap<>(Map.of("repeat_choice", "negative")));
        edited.setAdditionalFieldVersions(fields.getAnalysisFieldSnapshot(repeat.getId(), definitions).versions());
        edited.setResultDisplayConfigJson("{\"active\":false}");
        save(edited);
        assertEquals(new BigDecimal("3.000"), samples.get("601").getRemainingQuantity());
        assertEquals("negative", fields.getAnalysisValuesForFields(repeat.getId(), definitions).get("repeat_choice"));
        Analysis toValidate = analyses.get(repeat.getId());
        toValidate.setStatusId(statuses.getStatusID(AnalysisStatus.Finalized));
        toValidate.setSysUserId("1");
        var validationItem = new org.openelisglobal.resultvalidation.bean.AnalysisItem();
        validationItem.setAnalysisId(repeat.getId());
        validationItem.setAccessionNumber("S-TEST-001");
        validation.persistdata(List.of(), List.of(toValidate), new java.util.ArrayList<>(), List.of(validationItem),
                new java.util.ArrayList<>(), new java.util.ArrayList<>(), null, List.of(), "1");
        assertEquals(statuses.getStatusID(org.openelisglobal.common.services.StatusService.OrderStatus.Finished),
                orders.get("1").getStatusId());
        assertEquals(statuses.getStatusID(AnalysisStatus.BiologistRejected), analyses.get("1").getStatusId());
        assertEquals(Integer.valueOf(readyBefore),
                dashboard.getDasBoardTiles(null, null).getOrdersReadyForValidation());
        assertEquals("5415.1", samples.get("601").getCugCode());
        assertEquals(sampleCountBefore, samples.getAll().size());

    }

    @Test
    public void staleRepeatSubmissionRollsBackWithoutOverwritingOrConsumingAgain() {
        var first = pending("positive", "2");
        var stale = pending("negative", "2");
        save(first);
        assertThrows(AdditionalFieldConflictException.class, () -> save(stale));
        assertEquals(new BigDecimal("3.000"), samples.get("601").getRemainingQuantity());
        assertEquals(1, analyses.getCurrentAnalysesBySampleId("1").size());
        assertEquals("5415.1", samples.get("601").getCugCode());
    }

    @Test
    public void insufficientQuantityRollsBackTheNewAttemptAndAllAnswers() {
        var item = pending("positive", "6");
        assertThrows(IllegalArgumentException.class, () -> save(item));
        assertEquals(new BigDecimal("5.000"), samples.get("601").getRemainingQuantity());
        assertEquals(List.of("1"), analyses.getCurrentAnalysesBySampleId("1").stream().map(Analysis::getId).toList());
        assertEquals("5415.1", samples.get("601").getCugCode());
        assertEquals("negative",
                fields.getAnalysisValuesForFields("1", fields.getFieldsForTest("1", false, true)).get("repeat_choice"));
    }
}
