package org.openelisglobal.patient.form;

import java.util.List;

public record PatientsWithoutOrdersPage(List<PatientWithoutOrderRow> displayItems, long totalItems) {
}
