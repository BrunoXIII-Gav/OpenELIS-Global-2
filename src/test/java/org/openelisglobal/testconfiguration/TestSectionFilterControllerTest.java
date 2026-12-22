package org.openelisglobal.testconfiguration;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationDecision;
import org.openelisglobal.authorization.service.ModuleAuthorizationService.AuthorizationSource;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.common.constants.Constants;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.common.rest.DisplayListController;
import org.openelisglobal.common.services.DisplayListService;
import org.openelisglobal.common.util.DefaultConfigurationProperties;
import org.openelisglobal.common.util.IdValuePair;
import org.openelisglobal.internationalization.MessageUtil;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.login.valueholder.LoginUser;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.openelisglobal.role.service.RoleService;
import org.openelisglobal.role.valueholder.Role;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.spring.util.SpringContext;
import org.openelisglobal.systemuser.controller.rest.UnifiedSystemUserMenuRestController;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.systemuser.service.UnifiedSystemUserServiceImpl;
import org.openelisglobal.systemuser.service.UserService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.openelisglobal.test.dao.TestSectionDAO;
import org.openelisglobal.test.service.TestSectionService;
import org.openelisglobal.test.service.TestSectionServiceImpl;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class TestSectionFilterControllerTest {
    private Object previousFactory;
    private Object previousDisplayLists;
    private Object previousMessages;
    private RequestAttributes previousRequestAttributes;

    @Before
    public void configureStaticDependencies() {
        previousFactory = ReflectionTestUtils.getField(SpringContext.class, "factory");
        previousDisplayLists = ReflectionTestUtils.getField(DisplayListService.class, "instance");
        previousMessages = ReflectionTestUtils.getField(MessageUtil.class, "instance");
        var messages = new StaticMessageSource();
        messages.addMessage("date.format.formatKey", java.util.Locale.US, "MM/dd/yyyy");
        MessageUtil.setMessageSource(messages);
        previousRequestAttributes = RequestContextHolder.getRequestAttributes();
        var factory = mock(AutowireCapableBeanFactory.class);
        var properties = mock(DefaultConfigurationProperties.class);
        when(properties.getPropertyValue("page.defaultPageSize")).thenReturn("100");
        when(properties
                .getPropertyValue(org.openelisglobal.common.util.ConfigurationProperties.Property.DEFAULT_DATE_LOCALE))
                .thenReturn("en-US");
        when(factory.getBean(DefaultConfigurationProperties.class)).thenReturn(properties);
        ReflectionTestUtils.setField(SpringContext.class, "factory", factory);
    }

    @After
    public void restoreStaticDependencies() {
        ReflectionTestUtils.setField(SpringContext.class, "factory", previousFactory);
        ReflectionTestUtils.setField(DisplayListService.class, "instance", previousDisplayLists);
        ReflectionTestUtils.setField(MessageUtil.class, "instance", previousMessages);
        RequestContextHolder.setRequestAttributes(previousRequestAttributes);
    }

    @Test
    public void userManagementOffersOnlyUserCreatedUnitsWithoutChangingTheCachedList() throws Exception {
        var cached = List.of(new IdValuePair("36", "Hematology"), new IdValuePair("76", "Virology"),
                new IdValuePair("203", "Neurogenetica"));
        var lists = mock(DisplayListService.class);
        when(lists.getList(DisplayListService.ListType.TEST_SECTION_ACTIVE)).thenReturn(cached);
        ReflectionTestUtils.setField(DisplayListService.class, "instance", lists);
        var dao = mock(TestSectionDAO.class);
        when(dao.getUserCreatedTestSectionIds()).thenReturn(List.of("203"));
        var units = new TestSectionServiceImpl();
        ReflectionTestUtils.setField(units, "baseObjectDAO", dao);
        var controller = new UnifiedSystemUserMenuRestController();
        ReflectionTestUtils.setField(controller, "testSectionService", units);
        ReflectionTestUtils.setField(controller, "systemUserService", mock(SystemUserService.class));
        ReflectionTestUtils.setField(controller, "loginService", mock(LoginUserService.class));
        var request = new MockHttpServletRequest("GET", "/rest/SearchUnifiedSystemUserMenu");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertEquals(List.of(cached.get(2)), controller.showUnifiedSystemUserMenu(request).getTestSections());
        assertEquals(3, cached.size());
        assertEquals(cached, lists.getList(DisplayListService.ListType.TEST_SECTION_ACTIVE));
        when(dao.getUserCreatedTestSectionIds()).thenReturn(List.of());
        assertTrue(controller.showUnifiedSystemUserMenu(request).getTestSections().isEmpty());
    }

    @Test
    public void administratorFilterIncludesRoleAdministratorsAndPreservesStatusAndSearch() throws Exception {
        var lists = mock(DisplayListService.class);
        ReflectionTestUtils.setField(DisplayListService.class, "instance", lists);
        var accounts = mock(SystemUserService.class);
        var logins = mock(LoginUserService.class);
        var permissions = mock(UserPermissionService.class);
        var root = new SystemUser();
        root.setId("1");
        root.setLoginName("admin");
        root.setIsActive("Y");
        var roleAdmin = new SystemUser();
        roleAdmin.setId("115");
        roleAdmin.setLoginName("segundo");
        roleAdmin.setIsActive("Y");
        var inactive = new SystemUser();
        inactive.setId("116");
        inactive.setLoginName("inactive");
        inactive.setIsActive("N");
        var rootLogin = new LoginUser();
        rootLogin.setId(1);
        rootLogin.setLoginName("admin");
        rootLogin.setIsAdmin("Y");
        rootLogin.setPasswordExpiredDate(java.sql.Date.valueOf("2031-06-26"));
        when(logins.getAll()).thenReturn(List.of(rootLogin));
        when(accounts.getAll()).thenReturn(List.of(root, roleAdmin, inactive));
        when(permissions.hasPermission("115", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        when(permissions.hasPermission("116", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        var unified = new UnifiedSystemUserServiceImpl();
        ReflectionTestUtils.setField(unified, "loginService", logins);
        ReflectionTestUtils.setField(unified, "userPermissionService", permissions);
        var controller = new UnifiedSystemUserMenuRestController();
        ReflectionTestUtils.setField(controller, "testSectionService", mock(TestSectionService.class));
        ReflectionTestUtils.setField(controller, "systemUserService", accounts);
        ReflectionTestUtils.setField(controller, "loginService", logins);
        ReflectionTestUtils.setField(controller, "unifiedSystemUserService", unified);
        var request = new MockHttpServletRequest("GET", "/rest/SearchUnifiedSystemUserMenu");
        request.setParameter("filter", "isAdmin");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        var active = controller.showUnifiedSystemUserMenu(request);
        assertEquals(List.of("admin", "segundo"),
                active.getMenuList().stream().map(user -> user.getLoginName()).toList());
        assertEquals("2", active.getTotalRecordCount());
        request.setParameter("status", "inactive");
        assertEquals("inactive", controller.showUnifiedSystemUserMenu(request).getMenuList().get(0).getLoginName());
        request.setParameter("status", "all");
        request.setParameter("searchString", "segundo");
        assertEquals(List.of("segundo"), controller.showUnifiedSystemUserMenu(request).getMenuList().stream()
                .map(user -> user.getLoginName()).toList());
    }

    @Test
    public void resultsAndValidationFilterOnlyAfterResolvingAuthorizedUnits() {
        for (String roleName : List.of(Constants.ROLE_RESULTS, Constants.ROLE_VALIDATION)) {
            var controller = new DisplayListController();
            var users = mock(UserService.class);
            var roles = mock(RoleService.class);
            var units = mock(TestSectionService.class);
            var authorization = mock(ModuleAuthorizationService.class);
            ReflectionTestUtils.setField(controller, "userService", users);
            ReflectionTestUtils.setField(controller, "roleService", roles);
            ReflectionTestUtils.setField(controller, "testSectionService", units);
            ReflectionTestUtils.setField(controller, "moduleAuthorizationService", authorization);
            var request = new MockHttpServletRequest();
            var session = new UserSessionData();
            session.setSytemUserId(117);
            request.getSession().setAttribute(IActionConstants.USER_SESSION_DATA, session);
            var role = new Role();
            role.setId("7");
            when(roles.getRoleByName(anyString())).thenReturn(role);
            when(authorization.getAuthorization("117", "results", "read")).thenReturn(
                    new AuthorizationDecision(true, AuthorizationSource.LEGACY_PERMISSION, false, Set.of()));
            var created = new IdValuePair("27", "My unit");
            var allowed = List.of(new IdValuePair("1", "System unit"), created);
            when(users.getUserTestSections("117", "7")).thenReturn(allowed);
            when(units.filterUserCreatedTestSections(allowed)).thenReturn(List.of(created));
            assertEquals(List.of(created), controller.createUserTestSectionsList(request, roleName, false));
            verify(units).filterUserCreatedTestSections(allowed);
            when(users.getUserTestSections("117", null)).thenReturn(allowed);
            assertEquals(allowed, controller.createUserTestSectionsList(request, "ALL", false));
            verifyNoMoreInteractions(units);
        }
    }

    @Test
    public void dashboardAllKeepsAllUserCreatedUnitsForAdminWithoutRequiringAssignments() {
        for (boolean admin : List.of(true, false)) {
            var controller = new DisplayListController();
            var users = mock(UserService.class);
            var units = mock(TestSectionService.class);
            ReflectionTestUtils.setField(controller, "userService", users);
            ReflectionTestUtils.setField(controller, "testSectionService", units);
            var request = new MockHttpServletRequest();
            var session = new UserSessionData();
            session.setSytemUserId(117);
            session.setAdmin(admin);
            request.getSession().setAttribute(IActionConstants.USER_SESSION_DATA, session);
            var created = new IdValuePair("27", "My unit");
            var otherCreated = new IdValuePair("28", "Another user's unit");
            var system = new IdValuePair("1", "System unit");
            var authorized = admin ? List.of(system, created, otherCreated) : List.of(system, created);
            var expected = admin ? List.of(created, otherCreated) : List.of(created);
            when(users.getUserTestSections("117", null)).thenReturn(authorized);
            when(units.filterUserCreatedTestSections(authorized)).thenReturn(expected);
            assertEquals(expected, controller.createUserTestSectionsList(request, "ALL", true));
            verify(users).getUserTestSections("117", null);
            verify(units).filterUserCreatedTestSections(authorized);
        }
    }
}
