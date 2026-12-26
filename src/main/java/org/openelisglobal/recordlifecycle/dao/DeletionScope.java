package org.openelisglobal.recordlifecycle.dao;

import java.util.*;

/**
 * Internal IDs and versions only; never serialize clinical values into the
 * receipt.
 */
public class DeletionScope {
    public final Map<String, List<String>> ids = new TreeMap<>();
    public final Map<String, String> versions = new TreeMap<>();
    public final List<String> blockers = new ArrayList<>();
    public final List<String> externalTasks = new ArrayList<>();
    public boolean clinicalData;
    public final Set<String> labUnitIds = new TreeSet<>();
    public boolean unscopedClinicalData;
    public String fingerprint;

    public Map<String, Integer> counts() {
        Map<String, Integer> counts = new TreeMap<>();
        ids.forEach((k, v) -> counts.put(k, v.size()));
        return counts;
    }
}
