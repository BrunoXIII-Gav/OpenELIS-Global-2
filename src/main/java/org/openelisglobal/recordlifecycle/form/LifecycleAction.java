package org.openelisglobal.recordlifecycle.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LifecycleAction(@NotBlank @Size(max = 2000) String reason, String fingerprint, boolean confirmed) {
}
