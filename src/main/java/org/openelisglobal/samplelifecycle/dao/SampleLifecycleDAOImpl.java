package org.openelisglobal.samplelifecycle.dao;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.daoimpl.BaseDAOImpl;
import org.openelisglobal.common.util.NumericStringIdQuery;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.samplelifecycle.valueholder.SampleLifecycleEvent;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class SampleLifecycleDAOImpl extends BaseDAOImpl<SampleLifecycleEvent, String> implements SampleLifecycleDAO {
    public SampleLifecycleDAOImpl() {
        super(SampleLifecycleEvent.class);
    }

    private String items() {
        return "select i from SampleItem i join fetch i.sample s where exists(select h.id from SampleHuman h where h.sampleId=s.id and h.patientId=:patient) and not exists(select other.id from SampleHuman other where other.sampleId=s.id and other.patientId<>:patient) ";
    }

    @Override
    public List<SampleItem> patientItems(String patientId) {
        return NumericStringIdQuery
                .bind(entityManager.createQuery(items() + "order by i.id", SampleItem.class), "patient", patientId)
                .getResultList();
    }

    @Override
    public SampleItem patientItem(String patientId, String id, boolean lock) {
        if (lock && entityManager.find(org.openelisglobal.patient.valueholder.Patient.class, patientId,
                LockModeType.PESSIMISTIC_WRITE) == null)
            return null;
        var q = entityManager.createQuery(items() + "and i.id=:id", SampleItem.class);
        NumericStringIdQuery.bind(q, "patient", patientId);
        NumericStringIdQuery.bind(q, "id", id);
        var rows = q.getResultList();
        if (rows.isEmpty())
            return null;
        var row = rows.get(0);
        if (lock)
            entityManager.refresh(row, LockModeType.PESSIMISTIC_WRITE);
        return row;
    }

    @Override
    public List<SampleItem> descendants(Collection<String> parentIds) {
        var q = entityManager.createQuery(
                "select distinct i from SampleItem i join fetch i.sample where i.parentSampleItem.id in (:ids) or exists(select r.id from SampleItemAliquotRelationship r where r.childSampleItem.id=i.id and r.parentSampleItem.id in (:ids))",
                SampleItem.class);
        return NumericStringIdQuery.bindMany(q, "ids", parentIds).getResultList();
    }

    @Override
    public List<Analysis> analyses(Collection<String> itemIds, boolean lock) {
        var q = entityManager.createQuery(
                "select a from Analysis a join fetch a.sampleItem i join fetch i.sample join fetch a.test t left join fetch t.localizedTestName left join fetch a.testSection where i.id in (:ids) order by a.id",
                Analysis.class);
        var rows = NumericStringIdQuery.bindMany(q, "ids", itemIds).getResultList();
        if (lock)
            rows.forEach(row -> entityManager.refresh(row, LockModeType.PESSIMISTIC_WRITE));
        return rows;
    }

    @Override
    public boolean outsideDependencies(Collection<String> analysisIds, Collection<String> itemIds) {
        if (analysisIds.isEmpty())
            return false;
        var q = entityManager.createQuery(
                "select a.id from Analysis a where a.sampleItem.id not in (:items) and (a.parentAnalysis.id in (:ids) or a.amendsAnalysisId in (:ids) or a.repeatOfAnalysisId in (:ids) or a.parentResult.id in (select r.id from Result r where r.analysis.id in (:ids)))",
                String.class);
        NumericStringIdQuery.bindMany(q, "items", itemIds);
        NumericStringIdQuery.bindMany(q, "ids", analysisIds);
        if (!q.setMaxResults(1).getResultList().isEmpty())
            return true;
        var calculations = entityManager.createQuery(
                "select c.id from ResultCalculation c join c.testResultMap v where c.result.analysis.sampleItem.id not in (:items) and v in (select r.id from Result r where r.analysis.id in (:ids))",
                Integer.class);
        NumericStringIdQuery.bindMany(calculations, "items", itemIds);
        NumericStringIdQuery.bindMany(calculations, "ids", analysisIds);
        return !calculations.setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public List<String> resultVersions(Collection<String> ids) {
        if (ids.isEmpty())
            return List.of();
        List<String> versions = new ArrayList<>();
        for (String entity : List.of("Result", "AnalysisAdditionalFieldValue", "AnalysisAdditionalFieldFile",
                "AnalysisValidationApproval")) {
            String property = entity.equals("Result") ? "analysis.id" : "analysisId";
            var q = entityManager.createQuery(
                    "select e.id,e.lastupdated from " + entity + " e where e." + property + " in (:ids)",
                    Object[].class);
            if (entity.startsWith("AnalysisAdditional"))
                q.setParameter("ids", ids.stream().map(Integer::valueOf).toList());
            else
                NumericStringIdQuery.bindMany(q, "ids", ids);
            for (Object tuple : q.getResultList())
                versions.add(entity + ":" + Arrays.toString((Object[]) tuple));
        }
        var files = entityManager.createQuery(
                "select f.id,f.lastupdated from Analysis a join a.resultFile f where a.id in (:ids)", Object[].class);
        for (Object[] row : NumericStringIdQuery.bindMany(files, "ids", ids).getResultList())
            versions.add("ResultFile:" + Arrays.toString(row));
        var signatures = entityManager.createQuery(
                "select e.id,e.lastupdated from ResultSignature e where e.resultId in (select r.id from Result r where r.analysis.id in (:ids))",
                Object[].class);
        for (Object[] row : NumericStringIdQuery.bindMany(signatures, "ids", ids).getResultList())
            versions.add("ResultSignature:" + Arrays.toString(row));
        Collections.sort(versions);
        return versions;
    }

    @Override
    public SampleLifecycleEvent event(String id) {
        var q = entityManager.createQuery("from SampleLifecycleEvent e where e.sampleItemId=:id",
                SampleLifecycleEvent.class);
        var rows = NumericStringIdQuery.bind(q, "id", id).getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public void record(SampleLifecycleEvent event) {
        entityManager.persist(event);
        entityManager.flush();
    }

    @Override
    public void flush() {
        entityManager.flush();
    }
}
