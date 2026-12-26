package org.openelisglobal.common.rest.provider;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.services.StatusService.ExternalOrderStatus;
import org.openelisglobal.common.util.ConfigurationProperties.Property;
import org.openelisglobal.common.util.DefaultConfigurationProperties;
import org.openelisglobal.dataexchange.service.order.ElectronicOrderService;
import org.openelisglobal.internationalization.MessageUtil;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowService;
import org.openelisglobal.sample.bean.SampleTypeAdditionalFieldPayload;
import org.openelisglobal.sample.service.SampleService;
import org.openelisglobal.sample.service.SampleTypeAdditionalFieldService;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.spring.util.SpringContext;
import org.openelisglobal.typeofsample.valueholder.TypeOfSample;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

@RunWith(MockitoJUnitRunner.class)
public class PatientDashBoardSampleCompletionTest {
    @InjectMocks
    private PatientDashBoardProvider provider;
    @Mock
    private AnalysisService analyses;
    @Mock
    private IStatusService statuses;
    @Mock
    private SampleTypeAdditionalFieldService additionalFields;
    @Mock
    private AlternateOrderFlowService alternateFlow;
    @Mock
    private SampleService samples;
    @Mock
    private ElectronicOrderService electronicOrders;
    private SampleItem item;
    private Object previousFactory;
    private Object previousMessages;

    @Before
    public void setup() {
        previousFactory = ReflectionTestUtils.getField(SpringContext.class, "factory");
        previousMessages = ReflectionTestUtils.getField(MessageUtil.class, "instance");
        var factory = mock(AutowireCapableBeanFactory.class);
        var configuration = mock(DefaultConfigurationProperties.class);
        when(factory.getBean(DefaultConfigurationProperties.class)).thenReturn(configuration);
        // DateUtil reads this only before its shared formatter has been initialized.
        org.mockito.Mockito.lenient().when(configuration.getPropertyValue(Property.AmbiguousDateHolder))
                .thenReturn("X");
        ReflectionTestUtils.setField(SpringContext.class, "factory", factory);
        var messages = new StaticMessageSource();
        messages.addMessage("date.format.formatKey", Locale.US, "MM/dd/yyyy");
        MessageUtil.setMessageSource(messages);

        when(statuses.getStatusID(any(AnalysisStatus.class))).thenAnswer(call -> call.getArgument(0).toString());
        when(statuses.getStatusID(any(ExternalOrderStatus.class))).thenReturn("1");
        Sample sample = new Sample();
        sample.setId("81");
        item = new SampleItem();
        item.setId("55");
        item.setSample(sample);
        TypeOfSample type = new TypeOfSample();
        type.setId("2");
        item.setTypeOfSample(type);
        item.setCollectionDate(Timestamp.valueOf("2026-10-11 14:31:00"));
        Analysis analysis = new Analysis();
        analysis.setId("80");
        analysis.setSampleItem(item);
        analysis.setStatusId(AnalysisStatus.NotStarted.toString());
        when(analyses.getAnalysisStartedOrCompletedInDateRange(any(), any())).thenReturn(List.of(analysis));
    }

    @After
    public void restoreContext() {
        ReflectionTestUtils.setField(SpringContext.class, "factory", previousFactory);
        ReflectionTestUtils.setField(MessageUtil.class, "instance", previousMessages);
    }

    @Test
    public void collectedSampleWithoutACollectorAwaitsResultsInsteadOfCollection() {
        assertDashboardCounts(0, 1);
        item.setCollector(" ");
        assertDashboardCounts(0, 1);
    }

    @Test
    public void missingCollectionDateStillAwaitsCollection() {
        item.setCollectionDate(null);
        assertDashboardCounts(1, 0);
    }

    @Test
    public void requiredAdditionalFieldsStillControlDashboardCompletionWithoutACollector() {
        SampleTypeAdditionalFieldPayload field = new SampleTypeAdditionalFieldPayload();
        field.setFieldKey("tube_volume");
        field.setRequired(true);
        when(additionalFields.getFieldsForSampleType("2", false)).thenReturn(List.of(field));
        when(additionalFields.getFieldValuesForSampleItem("2", "55")).thenReturn(Map.of());
        assertDashboardCounts(1, 0);

        when(additionalFields.getFieldValuesForSampleItem("2", "55")).thenReturn(Map.of("tube_volume", "1"));
        assertDashboardCounts(0, 1);
    }

    private void assertDashboardCounts(int awaitingSample, int awaitingResults) {
        var metrics = provider.getDasBoardTiles("2026-10-01", "2026-10-31");
        assertEquals(awaitingSample, metrics.getAwaitingSample());
        assertEquals(Integer.valueOf(awaitingResults), metrics.getAwaitingResults());
    }
}
