package org.openelisglobal.sample.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import org.junit.Test;
import org.openelisglobal.sample.dao.SampleDAO;
import org.openelisglobal.sample.exception.AmbiguousCugException;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.sampleitem.dao.SampleItemDAO;
import org.springframework.test.util.ReflectionTestUtils;

public class SpecimenLookupIdentityTest {
    @Test
    public void permanentBarcodeDoesNotFallBackToAnAccessionPrefix() {
        var service = new org.objenesis.ObjenesisStd().newInstance(SampleServiceImpl.class);
        var items = mock(SampleItemDAO.class);
        var orders = mock(SampleDAO.class);
        ReflectionTestUtils.setField(service, "sampleItemDAO", items);
        ReflectionTestUtils.setField(service, "sampleDAO", orders);
        var original = new Sample();
        original.setId("10");
        when(items.findSampleByCugCode("OE-SI-100")).thenReturn(original);
        assertSame(original, service.getSampleByAccessionNumber("OE-SI-100"));
        assertNull(service.getSampleByAccessionNumber("OE-SI-101"));
        verifyZeroInteractions(orders);
    }

    @Test
    public void ambiguousCugCannotResolveToAnotherOrdersNumericAccession() {
        var service = new org.objenesis.ObjenesisStd().newInstance(SampleServiceImpl.class);
        var items = mock(SampleItemDAO.class);
        var orders = mock(SampleDAO.class);
        ReflectionTestUtils.setField(service, "sampleItemDAO", items);
        ReflectionTestUtils.setField(service, "sampleDAO", orders);
        when(items.findSampleByCugCode("6000.1")).thenThrow(new AmbiguousCugException());
        assertThrows(AmbiguousCugException.class, () -> service.getSampleByAccessionNumber("6000.1"));
        verifyZeroInteractions(orders);
    }
}
