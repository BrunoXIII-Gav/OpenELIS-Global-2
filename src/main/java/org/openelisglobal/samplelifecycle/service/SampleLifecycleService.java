package org.openelisglobal.samplelifecycle.service;

import java.util.List;
import org.openelisglobal.samplelifecycle.form.*;

public interface SampleLifecycleService {
    List<SampleLifecycleRecord> records(String patientId, String actor);

    SampleCascadePreview preview(String patientId, String sampleItemId, String actor);

    SampleCascadePreview previewOrder(String patientId, String orderId, String actor);

    void voidOrder(String patientId, String orderId, SampleLifecycleAction action, String actor, String operationId);

    void voidSample(String patientId, String sampleItemId, SampleLifecycleAction action, String actor);
}
