package org.openelisglobal.recordlifecycle.service;

/** One validation rule for legacy editing and sample management. */
public final class CancellationReason {
    private CancellationReason() {
    }

    public static void require(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 2000)
            throw new IllegalArgumentException("record.lifecycle.reasonRequired");
    }
}
