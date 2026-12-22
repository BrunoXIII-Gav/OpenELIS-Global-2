package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import org.junit.Test;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.*;
import org.openelisglobal.recordlifecycle.service.ClinicalRecordVisibility;
import org.openelisglobal.sampleitem.valueholder.SampleItem;

public class ClinicalRecordVisibilityTest {
    @Test
    public void hidesClosedSamplesAndAnalysesButKeepsUnchangedActiveSiblings() {
        var statuses = mock(IStatusService.class);
        when(statuses.matches("sample-canceled", SampleStatus.Canceled)).thenReturn(true);
        when(statuses.matches("test-canceled", AnalysisStatus.Canceled)).thenReturn(true);
        var item = new SampleItem();
        var test = new Analysis();
        test.setSampleItem(item);
        assertTrue(ClinicalRecordVisibility.current(test, statuses));
        item.setVoided(true);
        assertFalse(ClinicalRecordVisibility.current(test, statuses));
        item.setVoided(false);
        item.setStatusId("sample-canceled");
        assertFalse(ClinicalRecordVisibility.current(test, statuses));
        item.setStatusId("entered");
        test.setStatusId("test-canceled");
        assertFalse(ClinicalRecordVisibility.current(test, statuses));
        test.setStatusId("finalized");
        assertTrue(ClinicalRecordVisibility.current(test, statuses));
    }
}
