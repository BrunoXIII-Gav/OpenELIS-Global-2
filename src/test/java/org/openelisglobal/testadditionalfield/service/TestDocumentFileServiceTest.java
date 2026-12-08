package org.openelisglobal.testadditionalfield.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.junit.Test;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadPayload;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadService;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.dao.AnalysisAdditionalFieldFileDAO;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldFile;

public class TestDocumentFileServiceTest {
    @Test
    public void stores50MegabytesAsBinaryAndReturnsSmallJson() throws Exception {
        var files = mock(AnalysisAdditionalFieldFileDAO.class);
        var uploads = mock(TemporaryDocumentUploadService.class);
        var service = new TestDocumentFileService(files, uploads);
        var uploaded = file(new byte[50 * 1024 * 1024]);
        when(uploads.get("test-additional-field", "token")).thenReturn(Optional.of(uploaded));
        when(files.insert(any())).thenReturn("file-1");
        String reference = service.persistUpload(field(), 78, "token", "1");
        assertTrue(reference.length() < 300);
        var json = new ObjectMapper().readTree(reference);
        assertEquals("file-1", json.get("fileId").asText());
        assertEquals(50 * 1024 * 1024, json.get("fileSize").asInt());
        assertFalse(json.has("base64Content"));
        verify(files).insert(argThat(value -> value.getFileContent() == uploaded.getContent()));
    }

    @Test
    public void rejectsFilesAboveLimitAndDisallowedTypesAndExpiredTokens() {
        var files = mock(AnalysisAdditionalFieldFileDAO.class);
        var uploads = mock(TemporaryDocumentUploadService.class);
        var service = new TestDocumentFileService(files, uploads);
        assertThrows(IllegalArgumentException.class,
                () -> service.validate(field(), file(new byte[50 * 1024 * 1024 + 1])));
        var invalidType = file(new byte[5]);
        invalidType.setFileType("application/zip");
        assertThrows(IllegalArgumentException.class, () -> service.validate(field(), invalidType));
        assertThrows(IllegalArgumentException.class, () -> service.persistUpload(field(), 78, "expired", "1"));
        verifyZeroInteractions(files);
    }

    @Test
    public void validatesActualByteLengthAndChangesRevisionEvenWithIdenticalMetadata() throws Exception {
        var files = mock(AnalysisAdditionalFieldFileDAO.class);
        var uploads = mock(TemporaryDocumentUploadService.class);
        var service = new TestDocumentFileService(files, uploads);
        var existing = new AnalysisAdditionalFieldFile();
        existing.setId("file-1");
        when(files.findFile(78, 10)).thenReturn(Optional.of(existing));
        var uploaded = file(new byte[10]);
        uploaded.setFileSize(1L);
        when(uploads.get("test-additional-field", "token")).thenReturn(Optional.of(uploaded));
        String first = service.persistUpload(field(), 78, "token", "1");
        String second = service.persistUpload(field(), 78, "token", "1");
        assertNotEquals(first, second);
        assertEquals(10, new ObjectMapper().readTree(first).get("fileSize").asInt());
        verify(files, times(2)).update(existing);
    }

    private TestAdditionalFieldPayload field() {
        var field = new TestAdditionalFieldPayload();
        field.setId(10);
        field.setMetadataJson(
                "{\"document\":{\"maxSizeMb\":50,\"accept\":[\"application/pdf\",\"text/plain\",\"image/jpeg\",\"image/png\"]}}");
        return field;
    }

    @Test
    public void acceptsEachConfiguredMimeAndRejectsTokensForAnotherAnalysis() {
        var files = mock(AnalysisAdditionalFieldFileDAO.class);
        var uploads = mock(TemporaryDocumentUploadService.class);
        var service = new TestDocumentFileService(files, uploads);
        for (String type : java.util.List.of("application/pdf", "text/plain", "image/jpeg", "image/png")) {
            var uploaded = file(new byte[] { 1 });
            uploaded.setFileType(type);
            service.validate(field(), uploaded);
        }
        when(uploads.get("test-additional-field", "token")).thenReturn(Optional.of(file(new byte[] { 1 })));
        assertThrows(IllegalArgumentException.class, () -> service.persistUpload(field(), 79, "token", "1"));
        verifyZeroInteractions(files);
    }

    private TemporaryDocumentUploadPayload file(byte[] bytes) {
        var file = new TemporaryDocumentUploadPayload();
        file.setFileName("large.pdf");
        file.setFileType("application/pdf");
        file.setContent(bytes);
        file.setContextKey("78:10");
        return file;
    }
}
