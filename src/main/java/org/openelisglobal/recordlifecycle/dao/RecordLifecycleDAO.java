package org.openelisglobal.recordlifecycle.dao;

import java.util.List;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;

public interface RecordLifecycleDAO extends org.openelisglobal.common.dao.BaseDAO<RecordDeletionRequest, String> {
    DeletionScope patientScope(String patientId, boolean lock);

    DeletionScope userScope(String userId, boolean lock);

    void deactivateUser(String userId, String actorId);

    void deleteUnusedUser(String userId, String actorId);

    void purgePatient(String patientId, DeletionScope scope, RecordDeletionRequest request);

    boolean wasDeletedLogin(String normalizedLogin);

    void saveRequest(RecordDeletionRequest request);

    RecordDeletionRequest getRequest(String id, boolean lock);

    List<RecordDeletionRequest> externalFollowUpRecords();
}
