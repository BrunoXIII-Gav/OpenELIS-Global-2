package org.openelisglobal.recordlifecycle.dao;

import java.util.*;

/**
 * Suppress recreation of clinical snapshots only during a verified manifest
 * deletion.
 */
public final class ScopedClinicalDeletion implements AutoCloseable {
    private static final ThreadLocal<Map<String, Set<String>>> CURRENT = new ThreadLocal<>();

    private ScopedClinicalDeletion(Map<String, List<String>> manifest) {
        if (CURRENT.get() != null)
            throw new IllegalStateException("Nested clinical suppression");
        Map<String, Set<String>> scope = new HashMap<>();
        manifest.forEach((entity, ids) -> scope.put(entity, Set.copyOf(ids)));
        CURRENT.set(scope);
    }

    static ScopedClinicalDeletion open(DeletionScope scope) {
        return new ScopedClinicalDeletion(scope.ids);
    }

    public static boolean contains(String entity, String id) {
        var scope = CURRENT.get();
        return scope != null && scope.getOrDefault(entity, Set.of()).contains(id);
    }

    @Override
    public void close() {
        CURRENT.remove();
    }
}
