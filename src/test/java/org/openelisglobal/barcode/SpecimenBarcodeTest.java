package org.openelisglobal.barcode;

import static org.junit.Assert.*;

import org.junit.Test;
import org.openelisglobal.sampleitem.valueholder.SampleItem;

public class SpecimenBarcodeTest {
    @Test
    public void reusedCugNeverReusesThePhysicalBarcode() {
        var old = new SampleItem();
        old.setId("101");
        old.setCugCode("6000.1");
        old.setVoided(true);
        var replacement = new SampleItem();
        replacement.setId("102");
        replacement.setCugCode("6000.1");
        assertEquals("OE-SI-101", SpecimenBarcode.code(old, "legacy"));
        assertEquals("OE-SI-102", SpecimenBarcode.code(replacement, "legacy"));
        old.setCugCode("8000.1");
        assertEquals("OE-SI-101", SpecimenBarcode.code(old, "legacy"));
    }

    @Test
    public void unregisteredAndGenericLabelsKeepTheirExistingCode() {
        var item = new SampleItem();
        item.setCugCode("6000.1");
        assertEquals("legacy", SpecimenBarcode.code(item, "legacy"));
        item.setId("101");
        item.setCugCode(null);
        assertEquals("legacy", SpecimenBarcode.code(item, "legacy"));
    }
}
