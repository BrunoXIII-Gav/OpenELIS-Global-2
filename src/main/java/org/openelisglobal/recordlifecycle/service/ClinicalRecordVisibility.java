package org.openelisglobal.recordlifecycle.service;

import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.StatusService.AnalysisStatus;
import org.openelisglobal.common.services.StatusService.SampleStatus;
import org.openelisglobal.sampleitem.valueholder.SampleItem;

/**
 * Operational views exclude closed clinical rows; audit and deletion retain
 * them.
 */
public final class ClinicalRecordVisibility {
    private ClinicalRecordVisibility() {
    }

    public static boolean current(SampleItem item, IStatusService statuses) {
        return item != null && !item.isVoided()
                && (statuses == null || !statuses.matches(item.getStatusId(), SampleStatus.Canceled));
    }

    public static boolean current(Analysis analysis, IStatusService statuses) {
        return analysis != null && current(analysis.getSampleItem(), statuses)
                && (statuses == null || !statuses.matches(analysis.getStatusId(), AnalysisStatus.Canceled));
    }
}
