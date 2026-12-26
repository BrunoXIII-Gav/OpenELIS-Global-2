package org.openelisglobal.systemuser.service;

import java.util.List;
import java.util.stream.Collectors;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.login.valueholder.LoginUser;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.openelisglobal.systemuser.valueholder.UnifiedSystemUser;
import org.openelisglobal.userrole.service.UserRoleService;
import org.openelisglobal.userrole.valueholder.UserRole;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UnifiedSystemUserServiceImpl implements UnifiedSystemUserService {

    @Autowired
    SystemUserService systemUserService;
    @Autowired
    LoginUserService loginService;
    @Autowired
    UserRoleService userRoleService;
    @Autowired
    private UserPermissionService userPermissionService;

    @Override
    @Transactional(readOnly = true)
    public List<UnifiedSystemUser> filterAdministrators(List<UnifiedSystemUser> users) {
        if (users.isEmpty())
            return List.of();
        var administratorLogins = loginService.getAll().stream()
                .filter(login -> "Y".equalsIgnoreCase(login.getIsAdmin())).map(LoginUser::getLoginName)
                .collect(Collectors.toSet());
        return users.stream()
                .filter(user -> administratorLogins.contains(user.getLoginName())
                        || userPermissionService.hasPermission(user.getSystemUserId(), SystemPermission.GLOBAL_ADMIN))
                .toList();
    }

    @Override
    @Transactional
    public void deleteData(List<UserRole> userRoles, List<SystemUser> systemUsers, List<LoginUser> loginUsers,
            String sysUserId) {
        throw new IllegalStateException("record.lifecycle.reasonRequired");
    }
}
