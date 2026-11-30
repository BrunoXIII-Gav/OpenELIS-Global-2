package org.openelisglobal.reportdefinition.controller;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyZeroInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import org.openelisglobal.reportdefinition.form.ConsentTemplateConfigForm;
import org.openelisglobal.reports.service.ConsentTemplateService;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

public class ConsentTemplateUploadTest {
    private final ConsentTemplateRestController controller = new ConsentTemplateRestController();
    private final ConsentTemplateService service = Mockito.mock(ConsentTemplateService.class);

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(controller, "consentTemplateService", service);
    }

    @Test
    public void acceptsUploadsAboveTwoMegabytesThroughTenMegabytes() {
        for (int size : new int[] { 4 * 1024 * 1024, 10 * 1024 * 1024 }) {
            String content = "x".repeat(size);
            MockMultipartFile file = new MockMultipartFile("file", "large.jrxml", "application/xml",
                    content.getBytes(StandardCharsets.UTF_8));
            ConsentTemplateConfigForm parsed = new ConsentTemplateConfigForm();
            when(service.parseTemplate("large.jrxml", content)).thenReturn(parsed);

            ResponseEntity<?> response = controller.parseTemplate(file);

            assertEquals(200, response.getStatusCode().value());
            assertEquals(parsed, response.getBody());
            verify(service).parseTemplate("large.jrxml", content);
        }
    }

    @Test
    public void rejectsUploadsAboveTenMegabytesBeforeParsing() {
        MockMultipartFile file = new MockMultipartFile("file", "large.jrxml", "application/xml",
                new byte[10 * 1024 * 1024 + 1]);

        ResponseEntity<?> response = controller.parseTemplate(file);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(Map.of("error", "consent.template.error.file"), response.getBody());
        verifyZeroInteractions(service);
    }

    @Test
    public void rejectsEmptyUploadsBeforeParsing() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.jrxml", "application/xml", new byte[0]);

        ResponseEntity<?> response = controller.parseTemplate(file);

        assertEquals(400, response.getStatusCode().value());
        assertEquals(Map.of("error", "consent.template.error.file"), response.getBody());
        verifyZeroInteractions(service);
    }
}
