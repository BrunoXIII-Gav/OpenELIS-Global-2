package org.openelisglobal.recordlifecycle;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.Test;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.login.valueholder.LoginUser;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.openelisglobal.security.login.LocalAccountStatusFilter;
import org.openelisglobal.security.login.LocalAccountStatusService;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public class LocalAccountStatusTest {
    @Test
    public void samlOnlyUserNeedsAnActiveLocalIdentityButNoPasswordRecord() {
        var users = mock(SystemUserService.class);
        var logins = mock(LoginUserService.class);
        var service = new LocalAccountStatusService(users, logins);
        var user = new SystemUser();
        user.setId("9");
        user.setLoginName("saml");
        user.setIsActive("Y");
        when(users.getUserById("9")).thenReturn(user);
        when(logins.getMatch("loginName", "saml")).thenReturn(Optional.empty());
        assertTrue(service.isActive("9"));
        user.setIsActive("N");
        assertFalse(service.isActive("9"));
        user.setIsActive("Y");
        var login = new LoginUser();
        login.setAccountDisabled("Y");
        when(logins.getMatch("loginName", "saml")).thenReturn(Optional.of(login));
        assertFalse(service.isActive("9"));
        assertFalse(service.isActive("404"));
    }

    @Test
    public void existingSessionIsRejectedOnItsNextRequestWithoutCallingKeycloak() throws Exception {
        var accounts = mock(LocalAccountStatusService.class);
        var filter = new LocalAccountStatusFilter(accounts);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        var data = new UserSessionData();
        data.setSytemUserId(9);
        var session = new MockHttpSession();
        session.setAttribute(IActionConstants.USER_SESSION_DATA, data);
        request.setSession(session);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("saml", "", java.util.List.of()));
        try {
            filter.doFilter(request, response, chain);
            assertEquals(401, response.getStatus());
            assertTrue(session.isInvalid());
            assertNull(chain.getRequest());
            assertNull(SecurityContextHolder.getContext().getAuthentication());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
