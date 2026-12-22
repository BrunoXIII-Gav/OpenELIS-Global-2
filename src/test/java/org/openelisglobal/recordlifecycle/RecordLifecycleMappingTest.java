package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.*;
import org.hibernate.cfg.Configuration;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.Test;
import org.openelisglobal.recordlifecycle.dao.RecordLifecycleDAOImpl;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;
import org.openelisglobal.recordlifecycle.valueholder.RetiredPatientCode;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.springframework.test.util.ReflectionTestUtils;

public class RecordLifecycleMappingTest {
    public static Configuration configuration() throws Exception {
        var configuration = new Configuration().configure("hibernate/hibernate.cfg.xml");
        var scanner = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(Entity.class));
        for (var candidate : scanner.findCandidateComponents("org.openelisglobal"))
            configuration.addAnnotatedClass(Class.forName(candidate.getBeanClassName(), false,
                    RecordLifecycleMappingTest.class.getClassLoader()));
        configuration.setProperty("hibernate.temp.use_jdbc_metadata_defaults", "false");
        configuration.setProperty("hibernate.search.enabled", "false");
        configuration.setProperty("hibernate.hbm2ddl.auto", "none");
        return configuration;
    }

    @Test
    public void deployedLifecycleMigrationKeepsItsOriginalIdentityAndChecksum() throws Exception {
        String path = "liquibase/3.4.x.x/106-controlled-record-lifecycle.xml";
        var migration = new liquibase.Liquibase(path, new liquibase.resource.ClassLoaderResourceAccessor(),
                new liquibase.database.core.MockDatabase());
        var change = migration.getDatabaseChangeLog().getChangeSets().get(0);
        assertEquals("106-controlled-record-lifecycle", change.getId());
        assertEquals(path, change.getFilePath());
        // Deployed on 2026-12-21: never recreate its columns or erase receipts.
        assertEquals("8:31261ac78fe78876889c2f7e6737bd74", change.generateCheckSum().toString());
        var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var root = factory.newDocumentBuilder()
                .parse(getClass().getClassLoader().getResourceAsStream("liquibase/3.4.x.x/base.xml"));
        var includes = root.getElementsByTagName("include");
        int references = 0;
        for (int i = 0; i < includes.getLength(); i++) {
            var file = ((org.w3c.dom.Element) includes.item(i)).getAttribute("file");
            if (file.endsWith("-controlled-record-lifecycle.xml")) {
                assertEquals("106-controlled-record-lifecycle.xml", file);
                references++;
            }
        }
        assertEquals(1, references);
    }

    @Test
    public void newEntitiesBuildWithoutDatabase() {
        var config = new Configuration().addAnnotatedClass(RecordDeletionRequest.class)
                .addAnnotatedClass(RetiredPatientCode.class)
                .addAnnotatedClass(org.openelisglobal.resultlifecycle.valueholder.ResultLifecycleEvent.class)
                .addAnnotatedClass(org.openelisglobal.samplelifecycle.valueholder.SampleLifecycleEvent.class)
                .addAnnotatedClass(org.openelisglobal.orderlifecycle.valueholder.OrderLifecycleEvent.class);
        config.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        config.setProperty("hibernate.temp.use_jdbc_metadata_defaults", "false");
        config.setProperty("hibernate.search.enabled", "false");
        config.setProperty("hibernate.hbm2ddl.auto", "none");
        try (var factory = config.buildSessionFactory()) {
            assertEquals(5, factory.getMetamodel().getEntities().size());
        }
    }

    @Test
    public void everyMappedClinicalReferenceHasAnExplicitPolicy() throws Exception {
        try (var factory = configuration().buildSessionFactory()) {
            var em = mock(EntityManager.class);
            when(em.getEntityManagerFactory()).thenReturn(factory);
            var dao = new RecordLifecycleDAOImpl();
            ReflectionTestUtils.setField(dao, "entityManager", em);
            Map<String, org.hibernate.persister.entity.AbstractEntityPersister> mappings = ReflectionTestUtils
                    .invokeMethod(dao, "mappings");
            Set<String> clinical = (Set<String>) ReflectionTestUtils.getField(dao, "CLINICAL");
            assertFalse("A derived legacy view is not a deletion target", mappings.containsKey("SampleTracking"));
            assertTrue("Stored samples must still be checked", mappings.containsKey("Sample"));
            Set<String> special = Set.of("AuditEvent", "ArchivedAuditEvent", "History");
            var uncovered = new TreeSet<String>();
            for (var entry : mappings.entrySet())
                for (String property : entry.getValue().getPropertyNames()) {
                    String target = ReflectionTestUtils.invokeMethod(dao, "target", entry.getValue(), property);
                    if (target != null && clinical.contains(target) && !clinical.contains(entry.getKey())
                            && !special.contains(entry.getKey()))
                        uncovered.add(entry.getKey() + "." + property + "->" + target);
                }
            assertTrue(uncovered.toString(), uncovered.isEmpty());
        }
    }

    @Test
    public void allUserReferenceQueriesCompileAgainstActualApplicationMappings() throws Exception {
        try (var factory = configuration().buildSessionFactory()) {
            var actual = factory.unwrap(SessionFactoryImplementor.class);
            EntityManager em = mock(EntityManager.class);
            EntityManagerFactory emf = mock(EntityManagerFactory.class);
            when(em.getEntityManagerFactory()).thenReturn(emf);
            when(emf.unwrap(SessionFactoryImplementor.class)).thenReturn(actual);
            var user = new SystemUser();
            user.setId("99999");
            when(em.find(SystemUser.class, "99999")).thenReturn(user);
            when(em.createQuery(anyString())).thenAnswer(inv -> {
                String hql = inv.getArgument(0);
                actual.getQueryPlanCache().getHQLQueryPlan(hql, false, Map.of());
                var query = mock(org.hibernate.query.Query.class, RETURNS_SELF);
                when(query.unwrap(org.hibernate.query.Query.class)).thenReturn(query);
                when(query.getResultList()).thenReturn(List.of());
                return query;
            });
            var dao = new RecordLifecycleDAOImpl();
            ReflectionTestUtils.setField(dao, "entityManager", em);
            assertTrue(dao.userScope("99999", false).blockers.isEmpty());
        }
    }
}
