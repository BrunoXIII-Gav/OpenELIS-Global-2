package org.openelisglobal.samplelifecycle.form;

public record SampleLifecycleRecord(String sampleItemId, String cugCode, boolean annulled, String reason,
        String actorName, String occurredAt, boolean canVoid) {
}
