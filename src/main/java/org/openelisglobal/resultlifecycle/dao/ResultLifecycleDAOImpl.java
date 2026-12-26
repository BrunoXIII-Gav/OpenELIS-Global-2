package org.openelisglobal.resultlifecycle.dao;

import jakarta.persistence.*;
import java.util.List;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.util.NumericStringIdQuery;
import org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class ResultLifecycleDAOImpl extends org.openelisglobal.common.daoimpl.BaseDAOImpl<ResultLifecycleEvent, String>
        implements ResultLifecycleDAO {
    public ResultLifecycleDAOImpl() {
        super(ResultLifecycleEvent.class);
    }

    private String query() {
        return "select a from Analysis a join fetch a.sampleItem i join fetch i.sample s join fetch a.test t left join fetch a.testSection left join fetch t.localizedTestName where exists (select h.id from SampleHuman h where h.sampleId=s.id and h.patientId=:patientId) ";
    }

    @Override
    public List<Analysis> findPatientResults(String patientId) {
        var q = entityManager.createQuery(query() + "order by a.id desc", Analysis.class);
        return NumericStringIdQuery.bind(q, "patientId", patientId).getResultList();
    }

    @Override
    public Analysis lockPatientAnalysis(String patientId, String analysisId) {
        // Patient deletion and result actions take the parent lock in the same order.
        var patient = entityManager.find(org.openelisglobal.patient.valueholder.Patient.class, patientId,
                LockModeType.PESSIMISTIC_WRITE);
        if (patient == null)
            return null;
        var q = entityManager.createQuery(query() + "and a.id=:id", Analysis.class);
        NumericStringIdQuery.bind(q, "patientId", patientId);
        NumericStringIdQuery.bind(q, "id", analysisId);
        var rows = q.getResultList();
        if (rows.isEmpty())
            return null;
        var row = rows.get(0);
        entityManager.refresh(row, LockModeType.PESSIMISTIC_WRITE);
        return row;
    }

    @Override
    public ResultLifecycleEvent findEvent(String analysisId) {
        var q = entityManager.createQuery("from ResultLifecycleEvent e where e.analysisId=:id",
                ResultLifecycleEvent.class);
        var rows = NumericStringIdQuery.bind(q, "id", analysisId).getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public boolean hasAmendment(String analysisId) {
        var q = entityManager.createQuery("select a.id from Analysis a where a.amendsAnalysisId=:id", String.class);
        return !NumericStringIdQuery.bind(q, "id", analysisId).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public boolean hasResults(String analysisId) {
        var q = entityManager.createQuery("select r.id from Result r where r.analysis.id=:id", String.class);
        if (!NumericStringIdQuery.bind(q, "id", analysisId).setMaxResults(1).getResultList().isEmpty())
            return true;
        return !entityManager
                .createQuery("select v.id from AnalysisAdditionalFieldValue v where v.analysisId=:id", Integer.class)
                .setParameter("id", Integer.valueOf(analysisId)).setMaxResults(1).getResultList().isEmpty()
                || !entityManager
                        .createQuery("select v.id from AnalysisAdditionalFieldFile v where v.analysisId=:id",
                                String.class)
                        .setParameter("id", Integer.valueOf(analysisId)).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public String actorName(String id) {
        var user = entityManager.find(org.openelisglobal.systemuser.valueholder.SystemUser.class, id);
        return user == null ? id : user.getNameForDisplay();
    }

    @Override
    public void record(ResultLifecycleEvent event) {
        entityManager.persist(event);
        entityManager.flush();
    }
}
