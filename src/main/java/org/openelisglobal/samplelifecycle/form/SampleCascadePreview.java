package org.openelisglobal.samplelifecycle.form;

import java.util.List;

public record SampleCascadePreview(String sampleItemId, String fingerprint, boolean canVoid, List<String> blockers,
        List<Sample> samples, List<Test> tests) {
    public record Sample(String id, String sampleItemExternalId, String accessionNumber) {
    }

    public record Test(String analysisId, String sampleItemId, String testName, boolean recorded, boolean validated,
            boolean delivered, boolean alreadyClosed) {
    }
}
