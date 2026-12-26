package org.openelisglobal.orderlifecycle.service;

import java.util.List;
import org.openelisglobal.orderlifecycle.form.*;

public interface OrderLifecycleService {
    List<OrderLifecycleRecord> records(String patientId, String actor);

    OrderCascadePreview preview(String patientId, String sampleId, String actor);

    void voidOrder(String patientId, String sampleId, OrderLifecycleAction action, String actor);
}
