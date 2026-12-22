package org.openelisglobal.samplelifecycle.dao;

import java.util.*;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.dao.BaseDAO;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.samplelifecycle.valueholder.SampleLifecycleEvent;

public interface SampleLifecycleDAO extends BaseDAO<SampleLifecycleEvent, String> {
    List<SampleItem> patientItems(String patientId);

    SampleItem patientItem(String patientId, String sampleItemId, boolean lock);

    List<SampleItem> descendants(Collection<String> parentIds);

    List<Analysis> analyses(Collection<String> sampleItemIds, boolean lock);

    boolean outsideDependencies(Collection<String> analysisIds, Collection<String> sampleItemIds);

    List<String> resultVersions(Collection<String> analysisIds);

    SampleLifecycleEvent event(String sampleItemId);

    void record(SampleLifecycleEvent event);

    void flush();
}
