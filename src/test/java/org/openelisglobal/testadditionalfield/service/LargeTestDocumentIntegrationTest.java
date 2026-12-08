package org.openelisglobal.testadditionalfield.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.dbunit.database.DatabaseConnection;
import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.dbunit.operation.DatabaseOperation;
import org.hibernate.cfg.Configuration;
import org.junit.Test;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.common.documentupload.TemporaryDocumentUploadServiceImpl;
import org.openelisglobal.common.service.UserFieldOptionResolver;
import org.openelisglobal.testadditionalfield.bean.TestAdditionalFieldPayload;
import org.openelisglobal.testadditionalfield.controller.rest.TestAdditionalFieldRestController;
import org.openelisglobal.testadditionalfield.daoimpl.AnalysisAdditionalFieldFileDAOImpl;
import org.openelisglobal.testadditionalfield.daoimpl.AnalysisAdditionalFieldValueDAOImpl;
import org.openelisglobal.testadditionalfield.daoimpl.TestAdditionalFieldDefinitionDAOImpl;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldFile;
import org.openelisglobal.testadditionalfield.valueholder.AnalysisAdditionalFieldValue;
import org.openelisglobal.testadditionalfield.valueholder.TestAdditionalFieldDefinition;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.testcontainers.containers.PostgreSQLContainer;

public class LargeTestDocumentIntegrationTest {
    @Test
    public void five50MbUploadsPersistDownloadAndRollbackWithoutLargeJson() throws Exception {
        String url = System.getenv("DOCUMENT_UPLOAD_TEST_JDBC_URL");
        if (url != null) {
            if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/document_upload_test"))
                throw new IllegalArgumentException("Use a disposable localhost document_upload_test database");
            run(url, "dashboardtest", "");
        } else {
            try (var database = new PostgreSQLContainer<>("postgres:14.4")) {
                database.start();
                run(database.getJdbcUrl(), database.getUsername(), database.getPassword());
            }
        }
    }

    private void run(String url, String user, String password) throws Exception {
        try (var connection = DriverManager.getConnection(url, user, password)) {
            connection.createStatement().execute("DROP SCHEMA IF EXISTS clinlims CASCADE");
            connection.createStatement().execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
            for (String changelog : List.of("liquibase/analysis-document-baseline.xml", "liquibase/audit-baseline.xml",
                    "liquibase/3.4.x.x/088-complete-audit-trail.xml", "liquibase/3.4.x.x/089-audit-test-filter.xml"))
                new Liquibase(changelog, new ClassLoaderResourceAccessor(), new JdbcConnection(connection)).update("");
            var migration = new Liquibase("liquibase/3.4.x.x/106-analysis-document-files.xml",
                    new ClassLoaderResourceAccessor(), new JdbcConnection(connection));
            migration.update("");
            migration.rollback(1, "");
            migration.update("");
            var fixtures = new DatabaseConnection(connection, "clinlims");
            fixtures.getConfig().setProperty(org.dbunit.database.DatabaseConfig.PROPERTY_DATATYPE_FACTORY,
                    new org.dbunit.ext.postgresql.PostgresqlDataTypeFactory());
            DatabaseOperation.INSERT.execute(fixtures, new FlatXmlDataSetBuilder().setColumnSensing(true)
                    .build(getClass().getResourceAsStream("/testdata/large-test-documents.xml")));
            connection.commit();
        }
        var configuration = new Configuration().addAnnotatedClass(AnalysisAdditionalFieldFile.class)
                .addAnnotatedClass(AnalysisAdditionalFieldValue.class)
                .addAnnotatedClass(TestAdditionalFieldDefinition.class).addAnnotatedClass(AuditEvent.class);
        configuration.setProperty("hibernate.connection.url", url);
        configuration.setProperty("hibernate.connection.username", user);
        configuration.setProperty("hibernate.connection.password", password);
        configuration.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        configuration.setProperty("hibernate.default_schema", "clinlims");
        configuration.setProperty("hibernate.hbm2ddl.auto", "none");
        configuration.setProperty("hibernate.search.enabled", "false");
        try (var factory = configuration.buildSessionFactory()) {
            var manager = SharedEntityManagerCreator.createSharedEntityManager(factory);
            var transaction = new TransactionTemplate(new JpaTransactionManager(factory));
            var values = new AnalysisAdditionalFieldValueDAOImpl();
            var files = new AnalysisAdditionalFieldFileDAOImpl();
            var definitions = new TestAdditionalFieldDefinitionDAOImpl();
            for (Object dao : List.of(values, files, definitions))
                ReflectionTestUtils.setField(dao, "entityManager", manager);
            var uploads = new TemporaryDocumentUploadServiceImpl();
            var documents = new TestDocumentFileService(files, uploads);
            var service = new TestAdditionalFieldServiceImpl();
            ReflectionTestUtils.setField(service, "valueDAO", values);
            ReflectionTestUtils.setField(service, "definitionDAO", definitions);
            ReflectionTestUtils.setField(service, "documentFiles", documents);
            ReflectionTestUtils.setField(service, "temporaryDocumentUploadService", uploads);
            ReflectionTestUtils.setField(service, "userFieldOptionResolver", mock(UserFieldOptionResolver.class));
            var controller = new TestAdditionalFieldRestController();
            ReflectionTestUtils.setField(controller, "testAdditionalFieldService", service);
            ReflectionTestUtils.setField(controller, "documentAccess", mock(TestDocumentAccessService.class));
            var mvc = MockMvcBuilders.standaloneSetup(controller).build();
            var session = new MockHttpSession();
            Map<String, String> receipts = new HashMap<>();
            List<TestAdditionalFieldPayload> fields = new ArrayList<>();
            List<String> tokens = new ArrayList<>();
            var mapper = new ObjectMapper();
            for (int index = 0; index < 5; index++) {
                String key = "document_" + index;
                byte[] content = new byte[50 * 1024 * 1024];
                content[0] = (byte) (index + 1);
                var result = transaction.execute(status -> {
                    try {
                        return mvc.perform(multipart("/rest/test-additional-fields/files/upload")
                                .file(new MockMultipartFile("file", key + ".pdf", "application/pdf", content))
                                .param("testId", "100").param("analysisId", "78").param("fieldKey", key)
                                .session(session)).andReturn();
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                });
                var response = result.getResponse();
                if (response.getStatus() != 200)
                    throw new AssertionError("Upload failed", result.getResolvedException());
                assertEquals(response.getContentAsString(), 200, response.getStatus());
                String receipt = response.getContentAsString();
                assertTrue(receipt.length() < 400);
                receipts.put(key, receipt);
                tokens.add(mapper.readTree(receipt).get("uploadToken").asText());
                var field = new TestAdditionalFieldPayload();
                field.setId(20 + index);
                field.setTestId("100");
                field.setFieldKey(key);
                field.setFieldType("DOCUMENT");
                field.setActive(true);
                field.setMetadataJson("{\"document\":{\"maxSizeMb\":50,\"accept\":[\"application/pdf\"]}}");
                fields.add(field);
            }
            var request = new MockHttpServletRequest();
            request.setSession(session);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            try {
                transaction.execute(status -> {
                    service.validateAndPersistAnalysisValues("100", "78", receipts, "1", Map.of("100", fields), false);
                    return null;
                });
                for (String token : tokens)
                    assertTrue(uploads.get("test-additional-field", token).isEmpty());
                var snapshot = transaction.execute(status -> service.getAnalysisFieldSnapshot("78", fields));
                assertTrue(mapper.writeValueAsString(snapshot.values()).length() < 2000);
                for (int index = 0; index < 5; index++) {
                    String key = "document_" + index;
                    var file = transaction.execute(status -> service.getAnalysisDocument("78", key).orElseThrow());
                    assertEquals(50 * 1024 * 1024, file.getContent().length);
                    assertEquals(index + 1, file.getContent()[0]);
                    assertFalse(snapshot.values().get(key).contains("base64Content"));
                }
                assertEquals("legacy",
                        new String(transaction
                                .execute(status -> service.getAnalysisDocument("78", "legacy_document").orElseThrow())
                                .getContent(), java.nio.charset.StandardCharsets.UTF_8));
                // Failed saves retain uploaded bytes for retry and roll back both
                // the binary update and its field metadata/version.
                var replacement = new org.openelisglobal.common.documentupload.TemporaryDocumentUploadPayload();
                replacement.setFileName("replacement.pdf");
                replacement.setFileType("application/pdf");
                replacement.setContent(new byte[] { 99 });
                replacement.setContextKey("78:20");
                var token = uploads.store("test-additional-field", replacement).getUploadToken();
                assertThrows(IllegalArgumentException.class, () -> transaction.execute(status -> {
                    service.validateAndPersistAnalysisValues("100", "78",
                            Map.of("document_0", "{\"uploadToken\":\"" + token + "\"}"), "1", Map.of("100", fields),
                            false);
                    service.validateAndPersistAnalysisValues("100", "78",
                            Map.of("document_1", "{\"uploadToken\":\"expired\"}"), "1", Map.of("100", fields), false);
                    return null;
                }));
                assertTrue(uploads.get("test-additional-field", token).isPresent());
                assertEquals(snapshot.values(),
                        transaction.execute(status -> service.getAnalysisFieldSnapshot("78", fields)).values());
                assertEquals(50 * 1024 * 1024,
                        transaction.execute(status -> service.getAnalysisDocument("78", "document_0").orElseThrow())
                                .getContent().length);
                // A document reference from a different field is never accepted.
                assertThrows(IllegalArgumentException.class, () -> transaction.execute(status -> {
                    service.validateAndPersistAnalysisValues("100", "78",
                            Map.of("document_1", snapshot.values().get("document_0")), "1", Map.of("100", fields),
                            false);
                    return null;
                }));
            } finally {
                RequestContextHolder.resetRequestAttributes();
            }
        }
    }
}
