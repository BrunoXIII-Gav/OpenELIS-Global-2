package org.openelisglobal.recordlifecycle.service;

import java.util.List;
import java.util.Map;
import org.openelisglobal.recordlifecycle.form.DeletionPreview;
import org.openelisglobal.recordlifecycle.form.LifecycleAction;

public interface RecordLifecycleService {
    Map<String, Boolean> access(String actorId);

    DeletionPreview preview(String type, String id, String actorId);

    Map<String, Object> execute(String type, String id, LifecycleAction action, String actorId);

    void resolveExternal(String requestId, LifecycleAction action, String actorId);

    List<Map<String, Object>> externalFollowUp(String actorId);

    void deactivate(String userId, String reason, String actorId);
}
