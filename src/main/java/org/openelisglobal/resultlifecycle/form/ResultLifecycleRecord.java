package org.openelisglobal.resultlifecycle.form;

public record ResultLifecycleRecord(String analysisId, String accessionNumber, String sampleItemExternalId,
        String testName, String disposition, String reason, String actorName, String occurredAt,
        String replacementAnalysisId, String amendsAnalysisId, boolean canVoid, boolean canCorrect) {
}
