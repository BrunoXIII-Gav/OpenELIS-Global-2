package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.*;
import org.junit.*;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.common.util.DefaultConfigurationProperties;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.openelisglobal.security.login.CustomSSOAuthenticationSuccessHandler;
import org.openelisglobal.security.login.LocalAccountStatusService;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.spring.util.SpringContext;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.openelisglobal.userrole.service.UserRoleService;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.test.util.ReflectionTestUtils;

public class SamlAccountLifecycleTest {
    private Object oldFactory;

    @Before
    public void setup() {
        oldFactory = ReflectionTestUtils.getField(SpringContext.class, "factory");
        var factory = mock(AutowireCapableBeanFactory.class);
        var config = mock(DefaultConfigurationProperties.class);
        when(factory.getBean(DefaultConfigurationProperties.class)).thenReturn(config);
        when(config.getPropertyValue("permissions.agent")).thenReturn("ROLE");
        ReflectionTestUtils.setField(SpringContext.class, "factory", factory);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("keycloak-subject", "", List.of()));
    }

    @After
    public void cleanup() {
        ReflectionTestUtils.setField(SpringContext.class, "factory", oldFactory);
        SecurityContextHolder.clearContext();
    }

    @Test
    public void keycloakSubjectStillResolvesByUsernameAndOnlyActiveAccountsGetAnApplicationSession() {
        var handler = new CustomSSOAuthenticationSuccessHandler();
        var accounts = mock(LocalAccountStatusService.class);
        var users = mock(SystemUserService.class);
        ReflectionTestUtils.setField(handler, "localAccountStatusService", accounts);
        ReflectionTestUtils.setField(handler, "systemUserService", users);
        ReflectionTestUtils.setField(handler, "userPermissionService", mock(UserPermissionService.class));
        ReflectionTestUtils.setField(handler, "userRoleService", mock(UserRoleService.class));
        var user = new SystemUser();
        user.setId("42");
        user.setFirstName("Staff");
        user.setLastName("Account");
        user.setLoginName("staff");
        when(users.getMatch("loginName", "staff")).thenReturn(Optional.of(user));
        var principal = new DefaultSaml2AuthenticatedPrincipal("keycloak-subject",
                Map.of("username", List.of("staff")));
        var denied = new MockHttpServletRequest();
        denied.getSession().setAttribute(IActionConstants.USER_SESSION_DATA, new UserSessionData());
        denied.getSession().setAttribute(IActionConstants.PERMITTED_ACTIONS_MAP, Set.of("MasterListsPage"));
        assertThrows(IllegalStateException.class,
                () -> ReflectionTestUtils.invokeMethod(handler, "setupUserSession", denied, principal));
        assertNull(denied.getSession().getAttribute(IActionConstants.USER_SESSION_DATA));
        assertNull(denied.getSession().getAttribute(IActionConstants.PERMITTED_ACTIONS_MAP));
        when(accounts.isActive("42")).thenReturn(true);
        var accepted = new MockHttpServletRequest();
        ReflectionTestUtils.invokeMethod(handler, "setupUserSession", accepted, principal);
        var session = (UserSessionData) accepted.getSession().getAttribute(IActionConstants.USER_SESSION_DATA);
        assertEquals(42, session.getSystemUserId());
        assertEquals("staff", session.getLoginName());
        verify(users, never()).save(any());
    }
}
