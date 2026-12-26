package org.openelisglobal.security.login;

import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Local authorization remains authoritative even when Keycloak authenticates.
 */
@Service
public class LocalAccountStatusService {
    @org.springframework.beans.factory.annotation.Autowired
    private org.openelisglobal.recordlifecycle.dao.RecordLifecycleDAO lifecycle;
    private final SystemUserService users;
    private final LoginUserService logins;

    public LocalAccountStatusService(SystemUserService users, LoginUserService logins) {
        this.users = users;
        this.logins = logins;
    }

    @Transactional(readOnly = true)
    public boolean canProvision(String loginName) {
        return loginName != null && !lifecycle.wasDeletedLogin(loginName.toLowerCase(java.util.Locale.ROOT));
    }

    @Transactional(readOnly = true)
    public boolean isActive(String id) {
        var user = users.getUserById(id);
        if (user == null || !"Y".equalsIgnoreCase(user.getIsActive()))
            return false;
        var login = logins.getMatch("loginName", user.getLoginName());
        // SAML-only accounts do not require a local password record.
        return login.isEmpty() || !"Y".equalsIgnoreCase(login.get().getAccountDisabled());
    }
}
