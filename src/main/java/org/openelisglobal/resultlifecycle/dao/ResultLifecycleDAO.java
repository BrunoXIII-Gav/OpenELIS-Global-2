package org.openelisglobal.resultlifecycle.dao;

import java.util.List;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent;

public interface ResultLifecycleDAO extends org.openelisglobal.common.dao.BaseDAO<ResultLifecycleEvent, String> {
    List<Analysis> findPatientResults(String patientId);

    Analysis lockPatientAnalysis(String patientId, String analysisId);

    ResultLifecycleEvent findEvent(String analysisId);

    boolean hasAmendment(String analysisId);

    boolean hasResults(String analysisId);

    String actorName(String actorId);

    void record(ResultLifecycleEvent event);
}
