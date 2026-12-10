package org.openelisglobal.analysis.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openelisglobal.analysis.dao.AnalysisDAO;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.test.beanItems.TestResultItem;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.service.AdditionalFieldConflictException;
import org.openelisglobal.testadditionalfield.util.FieldVersion;

public class AnalysisRepeatServiceTest {
    private Object previousFactory;
    private Object previousMessages;
    private AnalysisDAO dao;
    private AnalysisService analyses;
    private IStatusService statuses;
    private AnalysisRepeatServiceImpl repeats;
    private Analysis previous;
    private TestResultItem item;

    @Before
    public void setup() {
        previousFactory = org.springframework.test.util.ReflectionTestUtils
                .getField(org.openelisglobal.spring.util.SpringContext.class, "factory");
        previousMessages = org.springframework.test.util.ReflectionTestUtils
                .getField(org.openelisglobal.internationalization.MessageUtil.class, "instance");
        var factory = mock(org.springframework.beans.factory.config.AutowireCapableBeanFactory.class);
        var configuration = mock(org.openelisglobal.common.util.DefaultConfigurationProperties.class);
        when(configuration.getPropertyValue(any(org.openelisglobal.common.util.ConfigurationProperties.Property.class)))
                .thenReturn("en-US");
        when(factory.getBean(org.openelisglobal.common.util.DefaultConfigurationProperties.class))
                .thenReturn(configuration);
        org.springframework.test.util.ReflectionTestUtils.setField(org.openelisglobal.spring.util.SpringContext.class,
                "factory", factory);
        var messages = new org.springframework.context.support.StaticMessageSource();
        messages.addMessage("date.format.formatKey", java.util.Locale.US, "MM/dd/yyyy");
        org.openelisglobal.internationalization.MessageUtil.setMessageSource(messages);
        dao = mock(AnalysisDAO.class);
        analyses = mock(AnalysisService.class);
        statuses = mock(IStatusService.class);
        when(statuses.matches("7", AnalysisStatus.BiologistRejected)).thenReturn(true);
        when(statuses.getStatusID(AnalysisStatus.NotStarted)).thenReturn("1");
        repeats = new AnalysisRepeatServiceImpl(dao, analyses, statuses);
        previous = new Analysis();
        previous.setId("40");
        previous.setRevision("3");
        previous.setStatusId("7");
        previous.setAnalysisType("MANUAL");
        previous.setSampleUsedQuantity(new BigDecimal("5"));
        SampleItem specimen = new SampleItem();
        specimen.setId("3");
        specimen.setQuantity(10.0);
        specimen.setRemainingQuantity(new BigDecimal("5"));
        previous.setSampleItem(specimen);
        var test = new org.openelisglobal.test.valueholder.Test();
        test.setId("10");
        previous.setTest(test);
        when(dao.getForRepeatUpdate("40")).thenReturn(previous);
        when(analyses.insert(any(Analysis.class))).thenAnswer(call -> {
            Analysis next = call.getArgument(0);
            next.setId("41");
            return "41";
        });
        item = new TestResultItem();
        item.setAnalysisId("40");
        item.setTestId("10");
        item.setRepeatRequested(true);
        item.setAdditionalFieldValues(new HashMap<>(Map.of("influenza_a", "positive")));
        item.setParentSampleUsageQuantity("2");
    }

    @org.junit.After
    public void restore() {
        org.springframework.test.util.ReflectionTestUtils.setField(org.openelisglobal.spring.util.SpringContext.class,
                "factory", previousFactory);
        org.springframework.test.util.ReflectionTestUtils
                .setField(org.openelisglobal.internationalization.MessageUtil.class, "instance", previousMessages);
    }

    @Test
    public void createsIndependentAttemptAndKeepsPreviousResultAndConsumption() {
        item.setResultId("30");
        repeats.prepareForResultEntry(List.of(item), "11");
        var next = ArgumentCaptor.forClass(Analysis.class);
        verify(analyses).insert(next.capture());
        assertEquals("40", next.getValue().getRepeatOfAnalysisId());
        assertEquals("4", next.getValue().getRevision());
        assertEquals("1", next.getValue().getStatusId());
        assertSame(previous.getSampleItem(), next.getValue().getSampleItem());
        assertNull(next.getValue().getSampleUsedQuantity());
        assertNull(next.getValue().getCompletedDate());
        assertNull(next.getValue().getDeliveredDate());
        assertNull(next.getValue().getResultFile());
        assertNotNull(next.getValue().getStartedDate());
        assertEquals("41", item.getAnalysisId());
        assertNull(item.getResultId());
        assertEquals("positive", item.getAdditionalFieldValues().get("influenza_a"));
        assertEquals(FieldVersion.of(null), item.getAdditionalFieldVersions().get("influenza_a"));
        assertEquals("2", item.getParentSampleUsageQuantity());
        assertEquals("7", previous.getStatusId());
        assertEquals("3", previous.getRevision());
        assertEquals(new BigDecimal("5"), previous.getSampleUsedQuantity());
        assertEquals(new BigDecimal("5"), previous.getSampleItem().getRemainingQuantity());
        verify(analyses, never()).update(any());
    }

    @Test
    public void showsBlankRepeatWithoutChangingPreviousValuesOrLockedConsumption() {
        var definition = new TestAdditionalFieldPayload();
        definition.setFieldKey("influenza_a");
        item.setAdditionalFieldDefinitions(List.of(definition));
        item.setResultValue("old result");
        item.setResultId("30");
        item.setParentSampleUsageQuantity("5");
        item.setParentSampleUsageLocked(true);
        item.setTechnicianSignatureId("12");
        item.setQualifiedResultValue("old detail");
        repeats.preparePendingResult(item, previous);
        assertTrue(item.isRepeatRequested());
        assertEquals("40", item.getRepeatOfAnalysisId());
        assertEquals("", item.getResultValue());
        assertNull(item.getResultId());
        assertNull(item.getTechnicianSignatureId());
        assertEquals("", item.getQualifiedResultValue());
        assertTrue(item.getAdditionalFieldValues().isEmpty());
        assertEquals(FieldVersion.of(null), item.getAdditionalFieldVersions().get("influenza_a"));
        assertNull(item.getParentSampleUsageQuantity());
        assertFalse(item.isParentSampleUsageLocked());
        assertEquals("enter", item.getResultEntryAction());
        assertEquals(new BigDecimal("5"), previous.getSampleUsedQuantity());
        verifyZeroInteractions(dao, analyses);
    }

    @Test
    public void staleRepeatCannotOverwriteTheNewAttemptOrConsumeSampleTwice() {
        when(dao.getRepeatForAnalysis("40")).thenReturn(new Analysis());
        AdditionalFieldConflictException conflict = assertThrows(AdditionalFieldConflictException.class,
                () -> repeats.prepareForResultEntry(List.of(item), "11"));
        assertEquals("RESULT_FIELD_SNAPSHOT_REQUIRED", conflict.getCode());
        verifyZeroInteractions(analyses);
    }

    @Test
    public void pageOpenedBeforeRepeatWasRequestedMustBeReloaded() {
        item.setRepeatRequested(false);
        assertThrows(AdditionalFieldConflictException.class, () -> repeats.prepareForResultEntry(List.of(item), "11"));
        verifyZeroInteractions(analyses);
    }

    @Test
    public void ordinaryEntryKeepsItsAnalysisAndExistingConsumption() {
        previous.setStatusId("15");
        item.setRepeatRequested(false);
        repeats.prepareForResultEntry(List.of(item), "11");
        assertEquals("40", item.getAnalysisId());
        assertEquals(new BigDecimal("5"), previous.getSampleUsedQuantity());
        verifyZeroInteractions(analyses);
    }

    @Test
    public void deliveredResultsCannotBeRepeatedThroughResultEntry() {
        previous.setDeliveredDate(java.sql.Date.valueOf("2026-01-01"));
        assertThrows(AdditionalFieldConflictException.class, () -> repeats.prepareForResultEntry(List.of(item), "11"));
        verifyZeroInteractions(analyses);
    }

    @Test
    public void multipleResultRowsOfOneAnalysisShareTheSameRepeatAttempt() {
        var other = new TestResultItem();
        other.setAnalysisId("40");
        other.setTestId("10");
        other.setRepeatRequested(true);
        repeats.prepareForResultEntry(List.of(item, other), "11");
        verify(analyses, times(1)).insert(any(Analysis.class));
        assertEquals("41", item.getAnalysisId());
        assertEquals("41", other.getAnalysisId());
        assertEquals("40", other.getRepeatOfAnalysisId());
    }
}
