package org.openelisglobal.resultlifecycle.form;

import jakarta.validation.constraints.*;

public record ResultLifecycleAction(@NotBlank @Size(max = 2000) String reason, boolean confirmed) {
}
