package org.openelisglobal.recordlifecycle.form;

import java.util.List;
import java.util.Map;

public record DeletionPreview(String targetType, String targetId, Map<String, Integer> counts, List<String> blockers,
        boolean clinicalData, String fingerprint, List<String> externalTasks, boolean canDelete,
        boolean canDeactivate) {
}
