package org.openelisglobal.orderlifecycle.dao;

import java.util.*;
import org.openelisglobal.common.dao.BaseDAO;
import org.openelisglobal.orderlifecycle.valueholder.OrderLifecycleEvent;
import org.openelisglobal.sample.valueholder.Sample;

public interface OrderLifecycleDAO extends BaseDAO<OrderLifecycleEvent, String> {
    List<Sample> patientOrders(String patientId);

    Sample patientOrder(String patientId, String sampleId, boolean lock);

    OrderLifecycleEvent event(String sampleId);

    List<String> closedOrders(Collection<String> sampleIds);

    boolean hasSpecializedData(String sampleId);

    void record(OrderLifecycleEvent event);
}
