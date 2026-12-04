package org.openelisglobal.testadditionalfield.service;

import java.util.List;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.common.constants.Constants;
import org.openelisglobal.result.service.ResultAuthorizationService;
import org.openelisglobal.resultvalidation.bean.AnalysisItem;
import org.openelisglobal.resultvalidation.service.ValidationAuthorizationService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TestDocumentAccessService {
    private final AnalysisService analyses;
    private final ResultAuthorizationService results;
    private final ValidationAuthorizationService validation;

    public TestDocumentAccessService(AnalysisService analyses, ResultAuthorizationService results,
            ValidationAuthorizationService validation) {
        this.analyses = analyses;
        this.results = results;
        this.validation = validation;
    }

    public void requireAccess(String userId, String analysisId, String testId, boolean write) {
        var analysis = analyses.get(analysisId);
        if (analysis == null || analysis.getTest() == null
                || (testId != null && !testId.equals(analysis.getTest().getId())))
            throw new AccessDeniedException("Document analysis does not match the selected test");
        for (String action : write ? List.of("enter", "update", "correct")
                : List.of("read", "enter", "update", "correct")) {
            if (results.filterAccessibleAnalysisIds(userId, List.of(analysisId), action, Constants.ROLE_RESULTS)
                    .contains(analysisId))
                return;
        }
        if (!write) {
            var item = new AnalysisItem();
            item.setAnalysisId(analysisId);
            item.setTestId(analysis.getTest().getId());
            for (String action : List.of("read", "validate"))
                if (validation.canAccessAllResults(userId, List.of(item), action, List.of(Constants.ROLE_VALIDATION)))
                    return;
        }
        throw new AccessDeniedException("User cannot access this analysis document");
    }
}
