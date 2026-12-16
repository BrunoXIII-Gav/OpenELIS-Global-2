package org.openelisglobal.analysis.service;

import java.util.List;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.test.beanItems.TestResultItem;

public interface AnalysisRepeatService {
    void prepareForResultEntry(List<TestResultItem> items, String actorId);

    void preparePendingResult(TestResultItem item, Analysis analysis);
}
