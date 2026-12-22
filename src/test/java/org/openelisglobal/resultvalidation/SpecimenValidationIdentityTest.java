package org.openelisglobal.resultvalidation;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;
import org.openelisglobal.resultvalidation.bean.AnalysisItem;
import org.openelisglobal.resultvalidation.controller.rest.AccessionValidationRestController;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.springframework.test.util.ReflectionTestUtils;

public class SpecimenValidationIdentityTest {
    @Test
    public void selectingAReplacementSpecimenDoesNotSelectTheOldResultsWithTheSameCug() {
        var controller = new org.objenesis.ObjenesisStd().newInstance(AccessionValidationRestController.class);
        var original = new AnalysisItem();
        original.setSampleItemId("1");
        original.setCugCode("6000.1");
        var replacement = new AnalysisItem();
        replacement.setSampleItemId("2");
        replacement.setCugCode("6000.1");
        var selected = new SampleItem();
        selected.setId("2");
        selected.setCugCode("6000.1");
        List<AnalysisItem> filtered = ReflectionTestUtils.invokeMethod(controller, "filterAnalysisItemsBySampleItem",
                List.of(original, replacement), selected);
        assertEquals(List.of(replacement), filtered);
    }
}
