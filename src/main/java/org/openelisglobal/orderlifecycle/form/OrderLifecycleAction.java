package org.openelisglobal.orderlifecycle.form;

public record OrderLifecycleAction(String reason, boolean confirmed, String fingerprint) {
}
