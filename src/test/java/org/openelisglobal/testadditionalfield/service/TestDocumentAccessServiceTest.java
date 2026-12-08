package org.openelisglobal.testadditionalfield.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.Test;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.constants.Constants;
import org.openelisglobal.result.service.ResultAuthorizationService;
import org.openelisglobal.resultvalidation.service.ValidationAuthorizationService;
import org.springframework.security.access.AccessDeniedException;

public class TestDocumentAccessServiceTest {
    @Test
    public void authorizesAnalysisScopeAndRejectsOtherTestsAndUsers() {
        var analyses = mock(AnalysisService.class);
        var results = mock(ResultAuthorizationService.class);
        var validation = mock(ValidationAuthorizationService.class);
        var service = new TestDocumentAccessService(analyses, results, validation);
        var test = new org.openelisglobal.test.valueholder.Test();
        test.setId("100");
        var analysis = new Analysis();
        analysis.setId("78");
        analysis.setTest(test);
        when(analyses.get("78")).thenReturn(analysis);
        when(results.filterAccessibleAnalysisIds("1", List.of("78"), "enter", Constants.ROLE_RESULTS))
                .thenReturn(List.of("78"));
        service.requireAccess("1", "78", "100", true);
        assertThrows(AccessDeniedException.class, () -> service.requireAccess("2", "78", "100", true));
        assertThrows(AccessDeniedException.class, () -> service.requireAccess("1", "78", "999", true));
        assertThrows(AccessDeniedException.class, () -> service.requireAccess("1", "99", null, false));
    }
}
