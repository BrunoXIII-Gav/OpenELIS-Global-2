package org.openelisglobal.resultlifecycle.service;

import java.util.List;
import org.openelisglobal.resultlifecycle.form.*;

public interface ResultLifecycleService {
    List<ResultLifecycleRecord> records(String patientId, String actorId);

    String correct(String patientId, String analysisId, ResultLifecycleAction action, String actorId);

    void voidForSample(String patientId, String analysisId, String reason, String actorId);

    void voidForOrder(String patientId, String analysisId, String reason, String actorId);

    void voidResult(String patientId, String analysisId, ResultLifecycleAction action, String actorId);
}
