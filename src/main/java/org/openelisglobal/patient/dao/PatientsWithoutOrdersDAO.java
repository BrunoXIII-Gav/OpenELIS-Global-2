package org.openelisglobal.patient.dao;

import java.util.List;

public interface PatientsWithoutOrdersDAO {
    long countPatients();

    List<String> findPatients(int offset, int limit);

    /** Internal patient ID and configured national identifier. */
    List<Object[]> findIdentifiers(List<String> patientIds);

    /** User ID and login name. */
    List<Object[]> findUsernames(List<String> userIds);

    /** Patient ID, actor ID, recorded actor name and timestamp, newest first. */
    List<Object[]> findAuditActors(List<String> patientIds);

    /** Same projection from the legacy patient/person audit trail. */
    List<Object[]> findLegacyActors(List<String> patientIds);
}
