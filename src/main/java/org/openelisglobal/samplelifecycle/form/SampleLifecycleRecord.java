package org.openelisglobal.samplelifecycle.form;

public record SampleLifecycleRecord(String sampleItemId, String sampleItemExternalId, boolean annulled, String reason,
        String actorName, String occurredAt, boolean canVoid) {
}
