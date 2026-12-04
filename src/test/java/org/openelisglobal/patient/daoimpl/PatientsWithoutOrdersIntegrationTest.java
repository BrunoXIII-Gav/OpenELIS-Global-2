package org.openelisglobal.patient.daoimpl;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.sql.DriverManager;
import org.dbunit.database.DatabaseConnection;
import org.dbunit.dataset.xml.FlatXmlDataSetBuilder;
import org.dbunit.operation.DatabaseOperation;
import org.hibernate.cfg.Configuration;
import org.junit.Test;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.patient.service.PatientAuthorizationService;
import org.openelisglobal.patient.service.PatientsWithoutOrdersServiceImpl;
import org.openelisglobal.sample.valueholder.PatientCugPrefix;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Exercises production mappings/HQL and numeric legacy IDs on real PostgreSQL.
 */
public class PatientsWithoutOrdersIntegrationTest {
    @Test
    public void listsOnlyUnassignedPatientsWithCugAndTheLatestRegistrationActor() throws Exception {
        String url = System.getenv("PATIENT_DASHBOARD_TEST_JDBC_URL");
        if (url != null) {
            if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/patient_dashboard_test"))
                throw new IllegalArgumentException("Use a disposable localhost patient_dashboard_test database");
            verifyDashboard(url, "dashboardtest", "");
        } else {
            try (var container = new PostgreSQLContainer<>("postgres:14.4")) {
                container.start();
                verifyDashboard(container.getJdbcUrl(), container.getUsername(), container.getPassword());
            }
        }
    }

    private void verifyDashboard(String url, String user, String password) throws Exception {
        Configuration config = new Configuration();
        for (String mapping : new String[] { "Patient", "Person", "SampleHuman", "History", "ReferenceTables",
                "SystemUser" })
            config.addResource("hibernate/hbm/" + mapping + ".hbm.xml");
        config.addAnnotatedClass(PatientCugPrefix.class);
        config.addAnnotatedClass(AuditEvent.class);
        config.setProperty("hibernate.connection.url", url);
        config.setProperty("hibernate.connection.username", user);
        config.setProperty("hibernate.connection.password", password);
        config.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        config.setProperty("hibernate.default_schema", "public");
        config.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        config.setProperty("hibernate.search.enabled", "false");
        config.setProperty("hibernate.query.factory_class",
                "org.hibernate.hql.internal.classic.ClassicQueryTranslatorFactory");
        try (var factory = config.buildSessionFactory();
                var em = factory.createEntityManager();
                var connection = DriverManager.getConnection(url, user, password)) {
            var fixture = new DatabaseConnection(connection, "public");
            fixture.getConfig().setProperty(org.dbunit.database.DatabaseConfig.PROPERTY_DATATYPE_FACTORY,
                    new org.dbunit.ext.postgresql.PostgresqlDataTypeFactory());
            DatabaseOperation.INSERT.execute(fixture, new FlatXmlDataSetBuilder().setColumnSensing(true)
                    .build(getClass().getResourceAsStream("/testdata/patients-without-orders.xml")));
            var dao = new PatientsWithoutOrdersDAOImpl();
            ReflectionTestUtils.setField(dao, "entityManager", em);
            var authorization = mock(PatientAuthorizationService.class);
            when(authorization.hasPermission("1", "read")).thenReturn(true);
            var service = new PatientsWithoutOrdersServiceImpl(dao, authorization);
            em.getTransaction().begin();
            assertEquals(3, service.countPatients("1"));
            var page = service.getPatients("1", 1, 100);
            assertEquals(3, page.totalItems());
            assertEquals(3, page.displayItems().size());
            assertTrue(page.displayItems().stream()
                    .noneMatch(row -> row.id().equals("12") || row.id().equals("13") || row.id().equals("14")));
            assertTrue(page.displayItems().stream().allMatch(row -> !row.cugCode().isBlank()));
            assertEquals("legacy-editor", page.displayItems().get(0).lastModifiedBy());
            assertEquals("registrar", page.displayItems().get(1).lastModifiedBy());
            assertEquals("editor", page.displayItems().get(2).lastModifiedBy());
            assertEquals("5425", page.displayItems().get(2).cugCode());
            assertEquals(page.displayItems().subList(0, 2), service.getPatients("1", 1, 2).displayItems());
            assertEquals(page.displayItems().subList(2, 3), service.getPatients("1", 2, 2).displayItems());
            assertTrue(service.getPatients("1", 3, 2).displayItems().isEmpty());
            // An order counts as assigned even before samples/tests are entered.
            DatabaseOperation.INSERT.execute(fixture, new FlatXmlDataSetBuilder()
                    .build(getClass().getResourceAsStream("/testdata/patients-without-orders-assigned.xml")));
            assertEquals(2, service.countPatients("1"));
            assertTrue(
                    service.getPatients("1", 1, 100).displayItems().stream().noneMatch(row -> row.id().equals("10")));
            em.getTransaction().commit();
        }
    }
}
