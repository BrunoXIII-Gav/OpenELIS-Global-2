package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.*;
import java.util.*;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.dbunit.database.DatabaseConnection;
import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.dbunit.operation.DatabaseOperation;
import org.junit.Test;
import org.openelisglobal.recordlifecycle.dao.RecordLifecycleDAOImpl;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Disposable database only: real graph, FK ordering, delivered locks and audit
 * protection.
 */
public class RecordLifecycleIntegrationTest extends org.openelisglobal.common.service.DatabaseCleanupIntegrationTest {
    @Override
    @Test
    public void cleanupPreservesConfigurationIdentitiesAndCountersAndArchivesOnlyClinicalHistory() throws Exception {
        // Override the inherited test: this class exercises patient-scoped suppression.
        try (var database = new PostgreSQLContainer<>("postgres:14.4")) {
            database.start();
            try (var c = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                    database.getPassword())) {
                c.createStatement().execute("CREATE SCHEMA clinlims; CREATE DOMAIN public.longtext AS text");
            }
            var config = RecordLifecycleMappingTest.configuration();
            config.setProperty("hibernate.connection.url", database.getJdbcUrl()
                    + (database.getJdbcUrl().contains("?") ? "&" : "?") + "currentSchema=clinlims,public");
            config.setProperty("hibernate.connection.username", database.getUsername());
            config.setProperty("hibernate.connection.password", database.getPassword());
            config.setProperty("hibernate.hbm2ddl.auto", "create-only");
            config.setProperty("hibernate.hbm2ddl.halt_on_error", "true");
            try (var factory = config.buildSessionFactory();
                    var c = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                            database.getPassword())) {
                // The unused SampleTracking view is absent on deployed installations.
                // Apply the real migration to a schema immediately preceding it, then validate
                // rollback/reapply.
                c.createStatement().execute(
                        "DROP TABLE clinlims.sampletracking; DROP TABLE clinlims.order_lifecycle_event; DROP TABLE clinlims.sample_lifecycle_event; DROP TABLE clinlims.result_lifecycle_event; DROP TABLE clinlims.record_deletion_request; DROP TABLE clinlims.retired_patient_code; ALTER TABLE clinlims.analysis DROP COLUMN cancellation_reason; ALTER TABLE clinlims.analysis DROP COLUMN amends_analysis_id; ALTER TABLE clinlims.analysis DROP COLUMN amendment_reason; ALTER TABLE clinlims.analysis DROP COLUMN repeat_of_analysis_id; ALTER TABLE clinlims.sample_item DROP COLUMN cancellation_reason");
                // Match migration 001-create-storage-hierarchy-tables.xml, rather than
                // Hibernate's generated schema: author IDs are VARCHAR(36), not INTEGER.
                for (String table : List.of("storage_room", "storage_device", "storage_shelf", "storage_rack",
                        "storage_box"))
                    c.createStatement().execute("ALTER TABLE clinlims." + table
                            + " ALTER COLUMN sys_user_id TYPE VARCHAR(36) USING sys_user_id::text");
                c.createStatement().execute(
                        "CREATE FUNCTION clinlims.protect_audit_event() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Audit events cannot be changed or deleted'; END $$; CREATE TRIGGER audit_event_no_change BEFORE UPDATE OR DELETE ON clinlims.audit_event FOR EACH ROW EXECUTE FUNCTION clinlims.protect_audit_event()");
                var amendmentMigration = new Liquibase("liquibase/3.4.x.x/102-analysis-amendment.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                amendmentMigration.getDatabase().setLiquibaseSchemaName("public");
                amendmentMigration.getDatabase().setDefaultSchemaName("clinlims");
                amendmentMigration.update("");
                new Liquibase("liquibase/3.4.x.x/107-analysis-repeat-attempt.xml", new ClassLoaderResourceAccessor(),
                        new JdbcConnection(c)).update("");
                new Liquibase("liquibase/3.4.x.x/103-delivered-analysis-lock.xml", new ClassLoaderResourceAccessor(),
                        new JdbcConnection(c)).update("");
                var migration = new Liquibase("liquibase/3.4.x.x/106-controlled-record-lifecycle.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                migration.update("");
                migration.rollback(1, "");
                migration.update("");
                var resultMigration = new Liquibase("liquibase/record-lifecycle-upgrade-test.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                resultMigration.update("");
                resultMigration.rollback(1, "");
                resultMigration.update("");
                var sampleMigration = new Liquibase("liquibase/3.4.x.x/110-sample-cascade-annulment.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                sampleMigration.update("");
                sampleMigration.rollback(1, "");
                sampleMigration.update("");
                var cugMigration = new Liquibase("liquibase/3.4.x.x/111-reusable-specimen-cug.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                cugMigration.update("");
                cugMigration.rollback(1, "");
                cugMigration.update("");
                var orderMigration = new Liquibase("liquibase/3.4.x.x/112-order-cascade-annulment.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                orderMigration.update("");
                orderMigration.rollback(1, "");
                orderMigration.update("");
                var directMigration = new Liquibase("liquibase/3.4.x.x/113-direct-patient-deletion.xml",
                        new ClassLoaderResourceAccessor(), new JdbcConnection(c));
                directMigration.update("");
                directMigration.rollback(1, "");
                directMigration.update("");
                String fixtureXml = new String(
                        getClass().getClassLoader().getResourceAsStream("testdata/database-cleanup.xml").readAllBytes(),
                        java.nio.charset.StandardCharsets.UTF_8).replace("delivered_date=\"2026-10-16\"", "")
                        .replaceAll("<cleanup_test_hold[^>]*/>", "")
                        .replace("<result ", "<result significant_digits=\"0\" grouping=\"0\" ");
                var fixture = new FlatXmlDataSetBuilder().setColumnSensing(true)
                        .build(new java.io.StringReader(fixtureXml));
                var dc = new DatabaseConnection(c, "clinlims");
                dc.getConfig().setProperty(org.dbunit.database.DatabaseConfig.PROPERTY_DATATYPE_FACTORY,
                        new org.dbunit.ext.postgresql.PostgresqlDataTypeFactory());
                DatabaseOperation.INSERT.execute(dc, fixture);
                c.createStatement().execute("UPDATE clinlims.analysis SET parent_result_id=1 WHERE id=1");
                c.createStatement().execute("UPDATE clinlims.analysis SET delivered_date='2026-10-16' WHERE id=1");
                c.commit();
                resultDisposition(c, factory);
                var dependencies = new FlatXmlDataSetBuilder().setColumnSensing(true).build(
                        getClass().getClassLoader().getResourceAsStream("testdata/record-lifecycle-dependencies.xml"));
                DatabaseOperation.INSERT.execute(dc, dependencies);
                c.commit();
                var usersFixture = new FlatXmlDataSetBuilder().setColumnSensing(true).build(new java.io.StringReader(
                        "<dataset><system_user id='15' login_name='unused' first_name='Unused' last_name='Account' is_active='Y' is_employee='Y' lastupdated='2026-10-15 08:00:00'/>"
                                + "<login_user id='15' login_name='unused' account_locked='N' account_disabled='N' is_admin='N' last_updated='2026-10-15 08:00:00'/>"
                                + "<system_user_role system_user_id='15' role_id='1'/></dataset>"));
                DatabaseOperation.INSERT.execute(dc, usersFixture);
                c.commit();
                storageAuthorsBlockUserDeletion(c, dc, factory);
                try (var em = factory.createEntityManager()) {
                    var dao = new RecordLifecycleDAOImpl();
                    ReflectionTestUtils.setField(dao, "entityManager", em);
                    em.getTransaction().begin();
                    assertTrue(dao.userScope("15", true).blockers.toString(),
                            dao.userScope("15", true).blockers.isEmpty());
                    assertFalse(dao.userScope("7", false).blockers.isEmpty());
                    dao.deactivateUser("15", "7");
                    em.getTransaction().commit();
                    assertEquals(1, count(c, "system_user", "id=15 AND is_active='N'"));
                    assertEquals(1, count(c, "login_user", "id=15 AND account_disabled='Y'"));
                    em.getTransaction().begin();
                    dao.deleteUnusedUser("15", "7");
                    em.getTransaction().commit();
                    assertEquals(0, count(c, "system_user", "id=15"));
                    assertEquals(0, count(c, "login_user", "id=15"));
                    assertEquals(0, count(c, "system_user_role", "system_user_id=15"));
                }
                // The production lock still refuses writes without a scoped deletion receipt.
                assertThrows(SQLException.class,
                        () -> c.createStatement().execute("DELETE FROM clinlims.result WHERE id=1"));
                c.rollback();
                crossPatientDependenciesBlock(c, factory);
                sampleCascade(c, factory);
                c.createStatement().execute(
                        "CREATE TABLE clinlims.lifecycle_test_hold(patient_id numeric REFERENCES clinlims.patient(id)); INSERT INTO clinlims.lifecycle_test_hold VALUES(10)");
                c.commit();
                try (var em = factory.createEntityManager()) {
                    var dao = new RecordLifecycleDAOImpl();
                    ReflectionTestUtils.setField(dao, "entityManager", em);
                    em.getTransaction().begin();
                    var preview = dao.patientScope("10", true);
                    var request = directRequest(preview);
                    dao.saveRequest(request);
                    assertThrows(RuntimeException.class, () -> dao.purgePatient("10", preview, request));
                    em.getTransaction().rollback();
                }
                assertEquals(1, count(c, "patient", "id=10"));
                assertEquals(1, count(c, "result", "id=1"));
                assertEquals(0, count(c, "record_deletion_request", "1=1"));
                assertEquals(0, count(c, "retired_patient_code", "1=1"));
                c.createStatement().execute("DROP TABLE clinlims.lifecycle_test_hold");
                c.commit();
                try (var em = factory.createEntityManager()) {
                    var dao = new RecordLifecycleDAOImpl();
                    ReflectionTestUtils.setField(dao, "entityManager", em);
                    em.getTransaction().begin();
                    var preview = dao.patientScope("10", true);
                    assertTrue(preview.blockers.toString(), preview.blockers.isEmpty());
                    assertTrue(preview.clinicalData);
                    assertEquals(Set.of("1", "2", "3", "4", "10", "11"), new HashSet<>(preview.ids.get("Analysis")));
                    assertEquals(List.of("103", "104"), preview.ids.get("Person"));
                    var request = directRequest(preview);
                    dao.saveRequest(request);
                    dao.purgePatient("10", preview, request);
                    request.setStatus("EXTERNAL_PENDING");
                    dao.saveRequest(request);
                    em.getTransaction().commit();
                }
                assertEquals(1, count(c, "record_deletion_request",
                        "execution_mode='DIRECT' AND clinical_data=true AND approved_by IS NULL AND requested_by='7'"));
                assertThrows(Exception.class, () -> directMigration.rollback(1, ""));
                c.rollback();
                assertEquals(0, count(c, "patient", "id=10"));
                assertEquals(3, count(c, "patient", "1=1"));
                assertEquals(0, count(c, "sample", "id=1"));
                assertEquals(0, count(c, "analysis", "id=1"));
                assertEquals(0, count(c, "result", "id=1"));
                assertEquals(0, count(c, "person", "id in (103,104)"));
                for (String table : List.of("order_lifecycle_event", "sample_lifecycle_event", "client_results_view",
                        "result_lifecycle_event", "result_calculation", "test_result_map", "inventory_usage",
                        "sample_additional_fields", "notebook_samples", "pathology_sample", "pathology_block",
                        "pathology_report", "cytology_sample", "cytology_diagnosis", "cytology_specimen_adequacy",
                        "cytology_slide", "cytology_report", "cytology_diagnosis_result_map",
                        "immunohistochemistry_sample", "immunohistochemistry_report", "analysis_notification_config",
                        "analysis_notification_config_config_option", "additional_contacts"))
                    assertEquals(table, 0, count(c, table, "1=1"));
                assertEquals(1, count(c, "sample", "id=2"));
                assertEquals(1, count(c, "sample_item", "id=2"));
                assertEquals(1, count(c, "notebook", "id=1 AND content='Shared protocol'"));
                assertEquals(1, count(c, "notebook_samples_list", "sample_item_id=2"));
                assertEquals(0, count(c, "notebook_samples_list", "sample_item_id=1"));
                assertEquals(1, count(c, "reflex_rule_action", "id=1"));
                assertEquals(1, count(c, "reflex_rule_condition", "id=1"));
                assertEquals(1, count(c, "calculation", "id=1"));
                assertEquals(1, count(c, "calculation_operation", "id=1"));
                assertEquals(1, count(c, "inventory_lot", "id=1 AND current_quantity=95"));
                assertEquals(1, count(c, "notification_config_option", "id=2"));
                assertEquals(0, count(c, "notification_config_option", "id=1"));
                assertEquals(1, count(c, "test_notification_config_config_option", "notification_config_option_id=2"));
                assertEquals(3, count(c, "person", "id in (100,101,102)"));
                assertEquals(1, count(c, "provider", "id=9"));
                assertEquals(2, count(c, "system_user", "1=1"));
                assertEquals(1, count(c, "record_deletion_request", "status='EXTERNAL_PENDING'"));
                assertEquals(1, count(c, "retired_patient_code", "prefix=1"));
                assertThrows(SQLException.class, () -> c.createStatement().execute("DELETE FROM clinlims.audit_event"));
                c.rollback();
            }
        }
    }

    private void storageAuthorsBlockUserDeletion(Connection c, DatabaseConnection dc,
            org.hibernate.SessionFactory factory) throws Exception {
        var fixture = new FlatXmlDataSetBuilder().setColumnSensing(true).build(new java.io.StringReader("<dataset>"
                + "<storage_room id='8600' fhir_uuid='00000000-0000-0000-0000-000000008600' name='Lifecycle storage' code='LCROOM' active='true' sys_user_id='7' last_updated='2026-10-15 08:00:00'/>"
                + "<storage_device id='8600' fhir_uuid='00000000-0000-0000-0000-000000008601' name='Lifecycle device' code='LCDEVICE' type='cabinet' active='true' parent_room_id='8600' sys_user_id='7' last_updated='2026-10-15 08:00:00'/>"
                + "<storage_shelf id='8600' fhir_uuid='00000000-0000-0000-0000-000000008602' label='Lifecycle shelf' code='LCSHELF' active='true' parent_device_id='8600' sys_user_id='7' last_updated='2026-10-15 08:00:00'/>"
                + "<storage_rack id='8600' fhir_uuid='00000000-0000-0000-0000-000000008603' label='Lifecycle rack' code='LCRACK' active='true' parent_shelf_id='8600' sys_user_id='7' last_updated='2026-10-15 08:00:00'/>"
                + "<storage_box id='8600' fhir_uuid='00000000-0000-0000-0000-000000008604' label='Lifecycle box' code='LCBOX' rows='9' columns='9' active='true' parent_rack_id='8600' sys_user_id='7' last_updated='2026-10-15 08:00:00'/>"
                + "</dataset>"));
        DatabaseOperation.INSERT.execute(dc, fixture);
        c.commit();
        for (var reference : Map.of("storage_room", "StorageRoom", "storage_device", "StorageDevice", "storage_shelf",
                "StorageShelf", "storage_rack", "StorageRack", "storage_box", "StorageBox").entrySet()) {
            c.createStatement()
                    .execute("UPDATE clinlims." + reference.getKey() + " SET sys_user_id='15' WHERE id=8600");
            c.commit();
            try (var em = factory.createEntityManager()) {
                var dao = new RecordLifecycleDAOImpl();
                ReflectionTestUtils.setField(dao, "entityManager", em);
                em.getTransaction().begin();
                assertTrue("Storage authorship must prevent deletion: " + reference.getValue(),
                        dao.userScope("15", false).blockers.contains(reference.getValue() + ".sysUserId"));
                em.getTransaction().commit();
            }
            c.createStatement().execute("UPDATE clinlims." + reference.getKey() + " SET sys_user_id='7' WHERE id=8600");
            c.commit();
        }
    }

    private void sampleCascade(Connection c, org.hibernate.SessionFactory factory) throws Exception {
        c.createStatement().execute(
                "INSERT INTO clinlims.result(id,lastupdated,analysis_id,value,significant_digits,grouping) VALUES(2,now(),2,'Synthetic amended result',0,0)");
        c.createStatement().execute(
                "UPDATE clinlims.analysis SET status_id=5,validation_date='2026-10-15',delivered_date='2026-10-16' WHERE id=2");
        c.createStatement().execute(
                "INSERT INTO clinlims.sample_cug_reservation(id,reserved_value,reservation_token,sample_id,patient_id,reserved_by_user_id,status,expires_at,sys_user_id,last_updated) VALUES(50,'1.1','synthetic-consumed-cug',1,10,7,'CONSUMED',now()+interval '1 day',7,now())");
        c.commit();
        var em = org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(factory);
        var dao = new org.openelisglobal.samplelifecycle.dao.SampleLifecycleDAOImpl();
        ReflectionTestUtils.setField(dao, "entityManager", em);
        var resultDao = new org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAOImpl();
        ReflectionTestUtils.setField(resultDao, "entityManager", em);
        var analysisService = org.mockito.Mockito.mock(org.openelisglobal.analysis.service.AnalysisService.class);
        org.mockito.Mockito.when(analysisService.update(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> em.merge(inv.getArgument(0)));
        var itemService = org.mockito.Mockito.mock(org.openelisglobal.sampleitem.service.SampleItemService.class);
        org.mockito.Mockito.when(itemService.update(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> em.merge(inv.getArgument(0)));
        var permissions = org.mockito.Mockito
                .mock(org.openelisglobal.authorization.service.ModuleAuthorizationService.class);
        org.mockito.Mockito
                .when(permissions.getAuthorization(org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(
                        new org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationDecision(
                                true,
                                org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationSource.MODULE_PERMISSION,
                                true, Set.of()));
        var patients = org.mockito.Mockito.mock(org.openelisglobal.patient.service.PatientAuthorizationService.class);
        org.mockito.Mockito.when(patients.canAccessPatient("7", "10", "read")).thenReturn(true);
        var statuses = org.mockito.Mockito.mock(org.openelisglobal.common.services.IStatusService.class);
        org.mockito.Mockito
                .when(statuses.getStatusID(org.openelisglobal.common.services.StatusService.AnalysisStatus.Canceled))
                .thenReturn("99");
        org.mockito.Mockito
                .when(statuses.getStatusID(org.openelisglobal.common.services.StatusService.SampleStatus.Canceled))
                .thenReturn("98");
        org.mockito.Mockito
                .when(statuses.matches(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers
                                .eq(org.openelisglobal.common.services.StatusService.AnalysisStatus.Canceled)))
                .thenAnswer(inv -> "99".equals(inv.getArgument(0)));
        org.mockito.Mockito
                .when(statuses.matches(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers
                                .eq(org.openelisglobal.common.services.StatusService.SampleStatus.Canceled)))
                .thenAnswer(inv -> "98".equals(inv.getArgument(0)));
        var audit = org.mockito.Mockito.mock(org.openelisglobal.audittrail.dao.AuditEventDAO.class);
        var failReceipt = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.when(audit.insert(org.mockito.ArgumentMatchers.any())).thenAnswer(inv -> {
            org.openelisglobal.audittrail.valueholder.AuditEvent event = inv.getArgument(0);
            if ("sampleDisposition".equals(event.getField()) && failReceipt.get())
                throw new IllegalStateException("Synthetic receipt failure");
            em.persist(event);
            return event.getId();
        });
        var tx = new org.springframework.transaction.interceptor.TransactionInterceptor(
                new org.springframework.orm.jpa.JpaTransactionManager(factory),
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource());
        var resultTarget = new org.openelisglobal.resultlifecycle.service.ResultLifecycleServiceImpl(resultDao,
                analysisService, permissions, patients, statuses, audit);
        var resultProxy = new org.springframework.aop.framework.ProxyFactory(resultTarget);
        resultProxy.addAdvice(tx);
        var results = (org.openelisglobal.resultlifecycle.service.ResultLifecycleService) resultProxy.getProxy();
        var reservations = new org.openelisglobal.sample.daoimpl.SampleCugReservationDAOImpl();
        ReflectionTestUtils.setField(reservations, "entityManager", em);
        var cugs = new org.openelisglobal.sample.service.SampleCugServiceImpl();
        ReflectionTestUtils.setField(cugs, "sampleCugReservationDAO", reservations);
        var target = new org.openelisglobal.samplelifecycle.service.SampleLifecycleServiceImpl(dao, resultDao, results,
                itemService, permissions, patients, statuses, audit, cugs);
        var proxy = new org.springframework.aop.framework.ProxyFactory(target);
        proxy.addAdvice(tx);
        var service = (org.openelisglobal.samplelifecycle.service.SampleLifecycleService) proxy.getProxy();
        var preview = service.preview("10", "1", "7");
        assertTrue(preview.blockers().toString(), preview.canVoid());
        assertEquals(2, preview.samples().size());
        assertEquals(4, preview.tests().size());
        assertTrue(preview.tests().stream()
                .anyMatch(test -> test.analysisId().equals("2") && test.validated() && test.delivered()));
        var action = new org.openelisglobal.samplelifecycle.form.SampleLifecycleAction("Synthetic erroneous specimen",
                true, preview.fingerprint());
        assertThrows(IllegalStateException.class, () -> service.voidSample("10", "1", action, "7"));
        assertEquals(0, count(c, "sample_lifecycle_event", "1=1"));
        assertEquals(0, count(c, "result_lifecycle_event", "analysis_id=2"));
        assertEquals(1, count(c, "sample_item", "id=1 AND voided=false"));
        assertEquals(1, count(c, "sample_cug_reservation", "reservation_token='synthetic-consumed-cug'"));
        assertEquals(1, count(c, "analysis", "id=2 AND delivered_date IS NOT NULL AND status_id=5"));
        failReceipt.set(false);
        service.voidSample("10", "1", action, "7");
        assertEquals(2, count(c, "sample_lifecycle_event", "sample_item_id in (1,3)"));
        assertEquals(0, count(c, "sample_cug_reservation", "reservation_token='synthetic-consumed-cug'"));
        // Existing immutable disposition events must be visible with their ledger
        // reasons, even though operational views hide the clinical rows.
        var auditQuery = new org.openelisglobal.audittrail.daoimpl.AuditEventDAOImpl();
        ReflectionTestUtils.setField(auditQuery, "entityManager", em);
        var auditTx = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.orm.jpa.JpaTransactionManager(factory));
        var auditPage = auditTx
                .execute(t -> auditQuery.search(new org.openelisglobal.audittrail.form.AuditEventFilter("1.1", null,
                        null, null, null, null, null, null, null, 0, 100)));
        assertTrue(auditPage.items().stream().anyMatch(
                e -> "sampleDisposition".equals(e.field()) && "Synthetic erroneous specimen".equals(e.reason())));
        assertTrue(auditPage.items().stream().anyMatch(
                e -> "resultDisposition".equals(e.field()) && "Synthetic erroneous specimen".equals(e.reason())));

        assertEquals(2, count(c, "sample_item", "id in (1,3) AND voided=true AND status_id=98"));
        assertEquals(4, count(c, "analysis", "id in (1,2,3,4) AND status_id=99"));
        assertEquals(1, count(c, "result", "id=2 AND value='Synthetic amended result'"));
        assertEquals(1, count(c, "analysis", "id=2 AND validation_date IS NOT NULL AND delivered_date IS NOT NULL"));
        assertEquals(1, count(c, "result_file", "id=1"));
        assertEquals(1, count(c, "sample_item", "id=2 AND voided=false"));
        for (String sql : List.of("UPDATE clinlims.sample_item SET quantity=999 WHERE id=1",
                "UPDATE clinlims.analysis SET status_id=1 WHERE id=2",
                "UPDATE clinlims.result SET value='Overwrite' WHERE id=2",
                "DELETE FROM clinlims.sample_lifecycle_event",
                "INSERT INTO clinlims.analysis(id,sampitem_id,analysis_type,referred_out,corrected) VALUES(998,1,'MANUAL',false,false)",
                "INSERT INTO clinlims.sample_item(id,samp_id,parent_sample_item_id,quantity,sort_order,rejected,voided) VALUES(998,1,1,1,1,false,false)")) {
            assertThrows(SQLException.class, () -> c.createStatement().execute(sql));
            c.rollback();
        }
        // Reuse after real delivered-result annulment, with the production mappings.
        var itemDao = new org.openelisglobal.sampleitem.daoimpl.SampleItemDAOImpl();
        ReflectionTestUtils.setField(itemDao, "entityManager", em);
        var prefixDao = new org.openelisglobal.sample.daoimpl.SampleCugPrefixDAOImpl();
        ReflectionTestUtils.setField(prefixDao, "entityManager", em);
        ReflectionTestUtils.setField(cugs, "sampleItemDAO", itemDao);
        ReflectionTestUtils.setField(cugs, "patientPrefixes", prefixDao);
        var template = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.orm.jpa.JpaTransactionManager(factory));
        assertEquals(Set.of("1", "3"),
                new HashSet<>(template.execute(t -> itemDao.findVoidedSampleItemIds(List.of("1", "2", "3")))));
        var request = new org.openelisglobal.sample.bean.SampleCugPreviewRequest();
        request.setPatientId("10");
        assertEquals("1.1", template.execute(t -> cugs.previewCugCode(request).getCugCode()));
        c.createStatement().execute(
                "INSERT INTO clinlims.sample_item(id,lastupdated,samp_id,quantity,sort_order,rejected,voided,cug_code) VALUES(900,now(),1,1,3,false,false,'1.1')");
        c.commit();
        assertEquals("1.2", template.execute(t -> cugs.previewCugCode(request).getCugCode()));
        assertThrows(org.openelisglobal.sample.exception.AmbiguousCugException.class,
                () -> template.execute(t -> itemDao.findSampleItemByCugCode("1.1")));
        assertEquals("1", template.execute(t -> itemDao.findSampleItemByCugCode("OE-SI-1").getId()));
        assertEquals("900", template.execute(t -> itemDao.findSampleItemByCugCode("OE-SI-900").getId()));
        assertEquals(1, count(c, "sample_item", "id=1 AND voided=true AND cug_code='1.1'"));
        assertEquals(1, count(c, "analysis", "id=2 AND delivered_date IS NOT NULL AND validation_date IS NOT NULL"));
        assertThrows(Exception.class, () -> new Liquibase("liquibase/3.4.x.x/111-reusable-specimen-cug.xml",
                new ClassLoaderResourceAccessor(), new JdbcConnection(c)).rollback(1, ""));
        c.rollback();
        orderCascade(c, factory, em, service, patients, permissions, resultDao, audit, tx);
    }

    private void orderCascade(Connection c, org.hibernate.SessionFactory factory, jakarta.persistence.EntityManager em,
            org.openelisglobal.samplelifecycle.service.SampleLifecycleService samples,
            org.openelisglobal.patient.service.PatientAuthorizationService patients,
            org.openelisglobal.authorization.service.ModuleAuthorizationService permissions,
            org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAO actors,
            org.openelisglobal.audittrail.dao.AuditEventDAO audit,
            org.springframework.transaction.interceptor.TransactionInterceptor tx) throws Exception {
        var fixture = new FlatXmlDataSetBuilder().setColumnSensing(true)
                .build(getClass().getClassLoader().getResourceAsStream("testdata/order-lifecycle.xml"));
        var dc = new DatabaseConnection(c, "clinlims");
        dc.getConfig().setProperty(org.dbunit.database.DatabaseConfig.PROPERTY_DATATYPE_FACTORY,
                new org.dbunit.ext.postgresql.PostgresqlDataTypeFactory());
        DatabaseOperation.INSERT.execute(dc, fixture);
        c.createStatement().execute(
                "UPDATE clinlims.analysis SET status_id=5,validation_date='2026-10-15',delivered_date='2026-10-16' WHERE id=11");
        c.commit();
        var dao = new org.openelisglobal.orderlifecycle.dao.OrderLifecycleDAOImpl();
        ReflectionTestUtils.setField(dao, "entityManager", em);
        var target = new org.openelisglobal.orderlifecycle.service.OrderLifecycleServiceImpl(dao, samples, patients,
                permissions, actors, audit);
        var proxy = new org.springframework.aop.framework.ProxyFactory(target);
        proxy.addAdvice(tx);
        var orders = (org.openelisglobal.orderlifecycle.service.OrderLifecycleService) proxy.getProxy();
        var specialized = orders.preview("10", "1", "7");
        assertFalse(specialized.canVoid());
        assertEquals(List.of("order.lifecycle.specializedData"), specialized.blockers());
        var preview = orders.preview("10", "3", "7");
        assertTrue(preview.blockers().toString(), preview.canVoid());
        assertEquals(3, preview.samples().size());
        assertEquals(2, preview.tests().size());
        assertTrue(preview.tests().stream().anyMatch(test -> test.delivered() && test.validated()));
        var action = new org.openelisglobal.orderlifecycle.form.OrderLifecycleAction("Synthetic wrong order", true,
                preview.fingerprint());
        var failReceipt = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(inv -> {
            org.openelisglobal.audittrail.valueholder.AuditEvent event = inv.getArgument(0);
            if ("orderDisposition".equals(event.getField()) && failReceipt.get())
                throw new IllegalStateException("Synthetic order receipt failure");
            em.persist(event);
            return event.getId();
        }).when(audit).insert(org.mockito.ArgumentMatchers.any());
        assertThrows(IllegalStateException.class, () -> orders.voidOrder("10", "3", action, "7"));
        assertEquals(0, count(c, "order_lifecycle_event", "sample_id=3"));
        assertEquals(0, count(c, "sample_lifecycle_event", "sample_item_id in (10,11,12)"));
        assertEquals(0, count(c, "result_lifecycle_event", "analysis_id in (10,11)"));
        assertEquals(3, count(c, "sample_item", "id in (10,11,12) AND voided=false"));
        assertEquals(1, count(c, "analysis", "id=11 AND status_id=5 AND delivered_date IS NOT NULL"));
        failReceipt.set(false);
        orders.voidOrder("10", "3", action, "7");
        assertEquals(1, count(c, "order_lifecycle_event", "sample_id=3 AND reason='Synthetic wrong order'"));
        assertEquals(3, count(c, "sample_item", "id in (10,11,12) AND voided=true AND status_id=98"));
        assertEquals(2, count(c, "analysis", "id in (10,11) AND status_id=99"));
        assertEquals(1, count(c, "result", "id=10 AND value='Synthetic order result'"));
        assertEquals(1, count(c, "result_file", "id=10 AND file_name='synthetic-order.pdf'"));
        assertEquals(1, count(c, "analysis", "id=11 AND delivered_date IS NOT NULL AND validation_date IS NOT NULL"));
        assertEquals(1, count(c, "sample_item", "id=2 AND voided=false"));
        assertThrows(IllegalStateException.class, () -> orders.voidOrder("10", "3", action, "7"));
        for (String mutation : List.of(
                "INSERT INTO clinlims.sample_item(id,lastupdated,samp_id,quantity,sort_order,rejected,voided) VALUES(950,now(),3,1,4,false,false)",
                "UPDATE clinlims.sample SET client_reference='overwrite' WHERE id=3",
                "UPDATE clinlims.sample_human SET patient_id=11 WHERE samp_id=3",
                "UPDATE clinlims.sample_item SET voided=false WHERE id=10",
                "UPDATE clinlims.result SET value='overwrite' WHERE id=10",
                "DELETE FROM clinlims.order_lifecycle_event WHERE sample_id=3")) {
            assertThrows(SQLException.class, () -> c.createStatement().execute(mutation));
            c.rollback();
        }
        var empty = orders.preview("10", "4", "7");
        assertTrue(empty.canVoid());
        assertTrue(empty.samples().isEmpty());
        orders.voidOrder("10", "4", new org.openelisglobal.orderlifecycle.form.OrderLifecycleAction(
                "Synthetic empty order", true, empty.fingerprint()), "7");
        assertEquals(1, count(c, "order_lifecycle_event", "sample_id=4"));
        assertTrue(
                orders.records("10", "7").stream().noneMatch(record -> Set.of("3", "4").contains(record.sampleId())));
        var auditDAO = new org.openelisglobal.audittrail.daoimpl.AuditEventDAOImpl();
        ReflectionTestUtils.setField(auditDAO, "entityManager", em);
        var template = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.orm.jpa.JpaTransactionManager(factory));
        var page = template.execute(
                t -> auditDAO.search(new org.openelisglobal.audittrail.form.AuditEventFilter("SYNTHETIC-ORDER-3", null,
                        null, null, null, null, null, null, null, 0, 100)));
        assertTrue(page.items().stream().anyMatch(
                event -> "orderDisposition".equals(event.field()) && "Synthetic wrong order".equals(event.reason())));
        assertEquals(Set.of("3", "4"),
                new HashSet<>(template.execute(t -> dao.closedOrders(List.of("1", "2", "3", "4")))));
    }

    private void crossPatientDependenciesBlock(Connection c, org.hibernate.SessionFactory factory) throws Exception {
        for (String mutation : List.of("UPDATE clinlims.immunohistochemistry_sample SET sample_id=2 WHERE id=3",
                "UPDATE clinlims.result_calculation SET patient_id=11,result_id=NULL WHERE id=1")) {
            c.createStatement().execute(mutation);
            c.commit();
            try (var em = factory.createEntityManager()) {
                var dao = new RecordLifecycleDAOImpl();
                ReflectionTestUtils.setField(dao, "entityManager", em);
                em.getTransaction().begin();
                var preview = dao.patientScope("10", false);
                assertTrue(preview.blockers.toString(),
                        preview.blockers.contains("record.lifecycle.sharedClinicalData"));
                em.getTransaction().rollback();
            }
            c.createStatement().execute("UPDATE clinlims.immunohistochemistry_sample SET sample_id=1 WHERE id=3");
            c.createStatement().execute("UPDATE clinlims.result_calculation SET patient_id=10,result_id=1 WHERE id=1");
            c.commit();
        }
    }

    private void resultDisposition(Connection c, org.hibernate.SessionFactory factory) throws Exception {
        // A delivered result may be annulled, but its original values and delivery
        // stay intact and become immutable, including through legacy save paths.
        c.createStatement().execute(
                "INSERT INTO clinlims.result_lifecycle_event(id,analysis_id,previous_status_id,canceled_status_id,kind,reason,actor_id,occurred_at,last_updated) VALUES('void-1',1,NULL,'99','VOID','Incorrect specimen','7',now(),now())");
        c.createStatement().execute(
                "UPDATE clinlims.analysis SET status_id='99',cancellation_reason='Incorrect specimen' WHERE id=1");
        c.commit();
        assertEquals(1, count(c, "analysis", "id=1 AND delivered_date IS NOT NULL AND status_id='99'"));
        assertEquals(1, count(c, "result", "id=1 AND value='Synthetic result'"));
        for (String sql : List.of("UPDATE clinlims.result SET value='Overwrite' WHERE id=1",
                "DELETE FROM clinlims.result WHERE id=1", "UPDATE clinlims.analysis SET status_id='98' WHERE id=1",
                "DELETE FROM clinlims.result_lifecycle_event WHERE id='void-1'",
                "UPDATE clinlims.analysis_additional_field_value SET field_value='Overwrite' WHERE id=1")) {
            assertThrows(SQLException.class, () -> c.createStatement().execute(sql));
            c.rollback();
        }
        try (var em = factory.createEntityManager()) {
            var dao = new org.openelisglobal.resultlifecycle.dao.ResultLifecycleDAOImpl();
            ReflectionTestUtils.setField(dao, "entityManager", em);
            em.getTransaction().begin();
            assertEquals(1, dao.findPatientResults("10").size());
            assertTrue(dao.hasResults("1"));
            assertFalse(dao.hasAmendment("1"));
            assertEquals("VOID", dao.findEvent("1").getKind());
            assertNotNull(dao.lockPatientAnalysis("10", "1"));
            assertNull(dao.lockPatientAnalysis("11", "1"));
            em.getTransaction().rollback();
        }
    }

    private RecordDeletionRequest directRequest(org.openelisglobal.recordlifecycle.dao.DeletionScope preview)
            throws Exception {
        var request = new RecordDeletionRequest();
        request.setId(UUID.randomUUID().toString());
        request.setTargetType("patient");
        request.setTargetId("10");
        request.setReason("Synthetic erroneous clinical record");
        request.setRequestedBy("7");
        request.setExecutionMode("DIRECT");
        request.setClinicalData(true);
        request.setStatus("EXECUTING");
        request.setCreatedAt(new Timestamp(System.currentTimeMillis()));
        request.setFingerprint(preview.fingerprint);
        request.setManifest(new ObjectMapper().writeValueAsString(preview.ids));
        request.setExternalTasks("[]");
        return request;
    }

    private long count(Connection c, String table, String where) throws SQLException {
        try (var rs = c.createStatement().executeQuery("select count(*) from clinlims." + table + " where " + where)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
