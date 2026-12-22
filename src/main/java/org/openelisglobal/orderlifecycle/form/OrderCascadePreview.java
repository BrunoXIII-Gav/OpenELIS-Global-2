package org.openelisglobal.orderlifecycle.form;

import java.util.List;
import org.openelisglobal.samplelifecycle.form.SampleCascadePreview;

public record OrderCascadePreview(String sampleId, String accessionNumber, String fingerprint, boolean canVoid,
        List<String> blockers, List<SampleCascadePreview.Sample> samples, List<SampleCascadePreview.Test> tests) {
}
