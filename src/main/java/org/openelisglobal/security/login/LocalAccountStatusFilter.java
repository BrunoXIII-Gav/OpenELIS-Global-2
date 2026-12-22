package org.openelisglobal.security.login;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reject revoked application sessions without logging out other Keycloak
 * clients.
 */
@Component
public class LocalAccountStatusFilter extends OncePerRequestFilter {
    private final LocalAccountStatusService accounts;

    public LocalAccountStatusFilter(LocalAccountStatusService accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        var session = request.getSession(false);
        Object data = session == null ? null : session.getAttribute(IActionConstants.USER_SESSION_DATA);
        if (data == null)
            data = request.getAttribute(IActionConstants.USER_SESSION_DATA);
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken) && data instanceof UserSessionData user
                && !accounts.isActive(Integer.toString(user.getSystemUserId()))) {
            if (session != null)
                session.invalidate();
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"account.inactive\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
