package org.openelisglobal.patient.service;

import org.openelisglobal.patient.form.PatientsWithoutOrdersPage;

public interface PatientsWithoutOrdersService {
    boolean canView(String userId);

    long countPatients(String userId);

    PatientsWithoutOrdersPage getPatients(String userId, int page, int pageSize);
}
