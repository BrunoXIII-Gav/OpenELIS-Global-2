package org.openelisglobal.samplelifecycle.form;

import jakarta.validation.constraints.*;

public record SampleLifecycleAction(@NotBlank @Size(max = 2000) String reason, boolean confirmed,
        @NotBlank @Size(max = 128) String fingerprint) {
}
