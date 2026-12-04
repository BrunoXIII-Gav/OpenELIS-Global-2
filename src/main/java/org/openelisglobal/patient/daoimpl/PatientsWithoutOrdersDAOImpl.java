package org.openelisglobal.patient.daoimpl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openelisglobal.audittrail.util.AuditModule;
import org.openelisglobal.common.daoimpl.BaseDAOImpl;
import org.openelisglobal.common.util.NumericStringIdQuery;
import org.openelisglobal.patient.dao.PatientsWithoutOrdersDAO;
import org.openelisglobal.patient.valueholder.Patient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
public class PatientsWithoutOrdersDAOImpl extends BaseDAOImpl<Patient, String> implements PatientsWithoutOrdersDAO {
    private static final String WITHOUT_ORDERS = "WHERE (p.isMerged = false OR p.isMerged IS NULL) "
            + "AND p.mergedIntoPatientId IS NULL "
            + "AND EXISTS (SELECT c.id FROM PatientCugPrefix c WHERE c.patientId = p.id AND c.prefix IS NOT NULL) "
            + "AND NOT EXISTS (SELECT sh.id FROM SampleHuman sh WHERE sh.patientId = p.id) ";

    public PatientsWithoutOrdersDAOImpl() {
        super(Patient.class);
    }

    @Override
    public long countPatients() {
        return entityManager.createQuery("SELECT count(p.id) FROM Patient p " + WITHOUT_ORDERS, Long.class)
                .getSingleResult();
    }

    @Override
    public List<String> findPatients(int offset, int limit) {
        // The application uses Hibernate's classic translator, which does not
        // support ON joins between unrelated entities. Fetch each projection in
        // bulk and let the service assemble it inside the same transaction.
        return entityManager
                .createQuery("SELECT p.id FROM Patient p " + WITHOUT_ORDERS + "ORDER BY p.id DESC", String.class)
                .setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    public List<Object[]> findPrefixes(List<String> patientIds) {
        if (patientIds.isEmpty())
            return List.of();
        return entityManager
                .createQuery("SELECT c.patientId, c.prefix, c.sysUserId FROM PatientCugPrefix c "
                        + "WHERE c.patientId IN (:ids)", Object[].class)
                .setParameter("ids", patientIds.stream().map(Integer::valueOf).toList()).getResultList();
    }

    @Override
    public List<Object[]> findUsernames(List<String> userIds) {
        if (userIds.isEmpty())
            return List.of();
        var query = entityManager.createQuery("SELECT u.id, u.loginName FROM SystemUser u WHERE u.id IN (:ids)",
                Object[].class);
        return NumericStringIdQuery.bindMany(query, "ids", userIds).getResultList();
    }

    @Override
    public List<Object[]> findAuditActors(List<String> patientIds) {
        if (patientIds.isEmpty())
            return List.of();
        StringBuilder where = new StringBuilder(" WHERE p.id IN (:ids) AND "
                + "(e.patientId = concat('', p.id) OR e.personId = concat('', p.person.id) OR (e.entityName = 'Patient' "
                + "AND e.entityId = concat('', p.id)) OR (e.entityName = 'Person' "
                + "AND e.entityId = concat('', p.person.id))) " + "AND e.action IN ('I', 'U') ");
        Map<String, Object> parameters = new LinkedHashMap<>();
        AuditModule.restrict(where, parameters, "patient");
        var query = entityManager.createQuery("SELECT p.id, e.actorId, e.actorName, e.occurredAt "
                + "FROM Patient p, AuditEvent e " + where + " ORDER BY e.occurredAt DESC, e.id DESC", Object[].class);
        parameters.forEach(query::setParameter);
        return NumericStringIdQuery.bindMany(query, "ids", patientIds).getResultList();
    }

    @Override
    public List<Object[]> findLegacyActors(List<String> patientIds) {
        if (patientIds.isEmpty())
            return List.of();
        var query = entityManager.createQuery(
                "SELECT p.id, u.loginName, h.timestamp " + "FROM Patient p, History h, ReferenceTables r, SystemUser u "
                        + "WHERE p.id IN (:ids) AND h.referenceTable = r.id AND h.sysUserId = u.id "
                        + "AND h.activity IN ('I', 'U') AND ((upper(r.tableName) = 'PATIENT' AND h.referenceId = p.id) "
                        + "OR (upper(r.tableName) = 'PERSON' AND h.referenceId = p.person.id)) "
                        + "ORDER BY h.timestamp DESC, h.id DESC",
                Object[].class);
        return NumericStringIdQuery.bindMany(query, "ids", patientIds).getResultList();
    }
}
