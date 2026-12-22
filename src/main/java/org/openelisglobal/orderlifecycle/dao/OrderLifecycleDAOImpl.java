package org.openelisglobal.orderlifecycle.dao;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.openelisglobal.common.daoimpl.BaseDAOImpl;
import org.openelisglobal.common.util.NumericStringIdQuery;
import org.openelisglobal.orderlifecycle.valueholder.OrderLifecycleEvent;
import org.openelisglobal.sample.valueholder.Sample;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class OrderLifecycleDAOImpl extends BaseDAOImpl<OrderLifecycleEvent, String> implements OrderLifecycleDAO {
    public OrderLifecycleDAOImpl() {
        super(OrderLifecycleEvent.class);
    }

    private String owned() {
        return "select s from Sample s where exists(select h.id from SampleHuman h where h.sampleId=s.id and h.patientId=:patient) "
                + "and not exists(select h.id from SampleHuman h where h.sampleId=s.id and (h.patientId is null or h.patientId<>:patient)) ";
    }

    public List<Sample> patientOrders(String patientId) {
        return NumericStringIdQuery
                .bind(entityManager.createQuery(owned() + "order by s.id", Sample.class), "patient", patientId)
                .getResultList();
    }

    public Sample patientOrder(String patientId, String sampleId, boolean lock) {
        if (lock && entityManager.find(org.openelisglobal.patient.valueholder.Patient.class, patientId,
                LockModeType.PESSIMISTIC_WRITE) == null)
            return null;
        var query = entityManager.createQuery(owned() + "and s.id=:id", Sample.class);
        NumericStringIdQuery.bind(query, "patient", patientId);
        NumericStringIdQuery.bind(query, "id", sampleId);
        var rows = query.getResultList();
        if (rows.isEmpty())
            return null;
        var order = rows.get(0);
        if (lock)
            entityManager.refresh(order, LockModeType.PESSIMISTIC_WRITE);
        return order;
    }

    public OrderLifecycleEvent event(String id) {
        var q = entityManager.createQuery("from OrderLifecycleEvent e where e.sampleId=:id", OrderLifecycleEvent.class);
        var rows = NumericStringIdQuery.bind(q, "id", id).getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<String> closedOrders(Collection<String> ids) {
        if (ids.isEmpty())
            return List.of();
        return NumericStringIdQuery.bindMany(entityManager.createQuery(
                "select e.sampleId from OrderLifecycleEvent e where e.sampleId in (:ids)", String.class), "ids", ids)
                .getResultList();
    }

    public boolean hasSpecializedData(String id) {
        for (String entity : List.of("PathologySample", "CytologySample", "ImmunohistochemistrySample")) {
            var query = entityManager.createQuery("select p.id from " + entity + " p where p.sample.id=:id",
                    Integer.class);
            if (!NumericStringIdQuery.bind(query, "id", id).setMaxResults(1).getResultList().isEmpty())
                return true;
        }
        return false;
    }

    public void record(OrderLifecycleEvent event) {
        entityManager.persist(event);
        entityManager.flush();
    }
}
