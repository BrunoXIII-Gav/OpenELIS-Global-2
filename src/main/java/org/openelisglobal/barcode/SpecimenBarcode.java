package org.openelisglobal.barcode;

import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.sampleitem.valueholder.SampleItem;

/** Machine-readable identity must survive cancellation and CUG reuse. */
public final class SpecimenBarcode {
    private SpecimenBarcode() {
    }

    public static String code(SampleItem item, String legacyCode) {
        return StringUtils.isNotBlank(item.getId()) && StringUtils.isNotBlank(item.getCugCode())
                ? "OE-SI-" + item.getId()
                : legacyCode;
    }
}
