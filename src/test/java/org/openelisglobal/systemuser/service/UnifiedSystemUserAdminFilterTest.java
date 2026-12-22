package org.openelisglobal.systemuser.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.login.valueholder.LoginUser;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.systemuser.valueholder.UnifiedSystemUser;
import org.springframework.test.util.ReflectionTestUtils;

public class UnifiedSystemUserAdminFilterTest {
    private final UnifiedSystemUserServiceImpl service = new UnifiedSystemUserServiceImpl();
    private final LoginUserService logins = mock(LoginUserService.class);
    private final UserPermissionService permissions = mock(UserPermissionService.class);

    @Before
    public void setup() {
        ReflectionTestUtils.setField(service, "loginService", logins);
        ReflectionTestUtils.setField(service, "userPermissionService", permissions);
    }

    @Test
    public void includesExplicitAndEffectiveRoleAdministratorsInTheOriginalOrder() {
        var explicit = user("1", "admin");
        var roleAdmin = user("115", "segundo");
        var externalAdmin = user("200", "external");
        var ordinary = user("42", "ordinary");
        var unsetFlag = user("43", "unset");
        when(logins.getAll()).thenReturn(
                List.of(login("admin", "Y"), login("segundo", "N"), login("ordinary", "N"), login("unset", null)));
        when(permissions.hasPermission("115", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);
        when(permissions.hasPermission("200", SystemPermission.GLOBAL_ADMIN)).thenReturn(true);

        assertEquals(List.of(roleAdmin, explicit, externalAdmin),
                service.filterAdministrators(List.of(ordinary, roleAdmin, explicit, unsetFlag, externalAdmin)));
    }

    @Test
    public void doesNotRestoreAdministratorsExcludedByOtherFilters() {
        var ordinary = user("42", "ordinary");
        when(logins.getAll()).thenReturn(List.of(login("admin", "Y")));
        assertTrue(service.filterAdministrators(List.of(ordinary)).isEmpty());
    }

    @Test
    public void emptyResultsDoNotQueryPermissionsOrLogins() {
        assertTrue(service.filterAdministrators(List.of()).isEmpty());
        verifyZeroInteractions(logins, permissions);
    }

    private UnifiedSystemUser user(String id, String loginName) {
        var user = new UnifiedSystemUser();
        user.setSystemUserId(id);
        user.setLoginName(loginName);
        return user;
    }

    private LoginUser login(String name, String administrator) {
        var login = new LoginUser();
        login.setLoginName(name);
        login.setIsAdmin(administrator);
        return login;
    }
}
