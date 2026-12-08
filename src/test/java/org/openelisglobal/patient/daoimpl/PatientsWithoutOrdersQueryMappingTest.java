package org.openelisglobal.patient.daoimpl;

import static org.mockito.Mockito.*;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.Collections;
import java.util.List;
import org.hibernate.cfg.Configuration;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Compiles the dashboard queries using the application's classic HQL
 * translator.
 */
public class PatientsWithoutOrdersQueryMappingTest {
    @Test
    public void queriesCompileWithTheProductionHibernateConfiguration() throws Exception {
        var configuration = new Configuration().configure("hibernate/hibernate.cfg.xml");
        var scanner = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(Entity.class));
        for (var candidate : scanner.findCandidateComponents("org.openelisglobal"))
            configuration
                    .addAnnotatedClass(Class.forName(candidate.getBeanClassName(), false, getClass().getClassLoader()));
        configuration.setProperty("hibernate.temp.use_jdbc_metadata_defaults", "false");
        configuration.setProperty("hibernate.search.enabled", "false");
        configuration.setProperty("hibernate.hbm2ddl.auto", "none");
        try (var factory = configuration.buildSessionFactory()) {
            var actual = factory.unwrap(SessionFactoryImplementor.class);
            EntityManager manager = mock(EntityManager.class);
            when(manager.createQuery(anyString(), any(Class.class))).thenAnswer(call -> {
                actual.getQueryPlanCache().getHQLQueryPlan(call.getArgument(0), false, Collections.emptyMap());
                TypedQuery<?> query = mock(org.hibernate.query.Query.class, RETURNS_SELF);
                when(query.unwrap(org.hibernate.query.Query.class)).thenReturn((org.hibernate.query.Query) query);
                if (call.getArgument(1) == Long.class)
                    doReturn(0L).when(query).getSingleResult();
                else
                    doReturn(List.of()).when(query).getResultList();
                return query;
            });
            var dao = new PatientsWithoutOrdersDAOImpl();
            ReflectionTestUtils.setField(dao, "entityManager", manager);
            dao.countPatients();
            dao.findPatients(0, 100);
            dao.findIdentifiers(List.of("10"));
            dao.findUsernames(List.of("1"));
            dao.findAuditActors(List.of("10"));
            dao.findLegacyActors(List.of("10"));
        }
    }
}
