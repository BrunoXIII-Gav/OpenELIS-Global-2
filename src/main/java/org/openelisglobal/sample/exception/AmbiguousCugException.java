package org.openelisglobal.sample.exception;

/**
 * A reused CUG must never silently resolve an old label to a newer specimen.
 */
public class AmbiguousCugException extends org.openelisglobal.common.exception.LIMSRuntimeException {
    public static final String CODE = "sample.cug.ambiguous";

    public AmbiguousCugException() {
        super(CODE);
    }
}
