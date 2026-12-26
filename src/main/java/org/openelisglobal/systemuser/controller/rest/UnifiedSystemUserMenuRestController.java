package org.openelisglobal.systemuser.controller.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.common.controller.BaseMenuController;
import org.openelisglobal.common.form.AdminOptionMenuForm;
import org.openelisglobal.common.services.DisplayListService;
import org.openelisglobal.common.services.DisplayListService.ListType;
import org.openelisglobal.common.util.ConfigurationProperties;
import org.openelisglobal.common.util.DateUtil;
import org.openelisglobal.common.util.IdValuePair;
import org.openelisglobal.common.validator.BaseErrors;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.login.valueholder.LoginUser;
import org.openelisglobal.systemuser.form.UnifiedSystemUserMenuForm;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.openelisglobal.systemuser.service.UnifiedSystemUserService;
import org.openelisglobal.systemuser.service.UserService;
import org.openelisglobal.systemuser.valueholder.SystemUser;
import org.openelisglobal.systemuser.valueholder.UnifiedSystemUser;
import org.openelisglobal.test.service.TestSectionService;
import org.openelisglobal.userrole.service.UserRoleService;
import org.openelisglobal.userrole.valueholder.LabUnitRoleMap;
import org.openelisglobal.userrole.valueholder.UserLabUnitRoles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.BindingResult;
import org.springframework.validation.Errors;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rest")
public class UnifiedSystemUserMenuRestController extends BaseMenuController<UnifiedSystemUser> {

    // private static final String FWD_SUCCESS = "success";
    private static final String FWD_FAIL = "fail";
    private static final String FWD_SUCCESS_DELETE = "User Delete Success";
    private static final String FWD_FAIL_DELETE = "User Delete Fail";

    private static final String[] ALLOWED_FIELDS = new String[] { "selectedIDs*", "reason" };

    @Autowired
    SystemUserService systemUserService;
    @Autowired
    LoginUserService loginService;
    @Autowired
    UserRoleService userRoleService;
    @Autowired
    UnifiedSystemUserService unifiedSystemUserService;
    @Autowired
    private org.openelisglobal.recordlifecycle.service.RecordLifecycleService recordLifecycleService;
    @Autowired
    private UserService userService;
    @Autowired
    private TestSectionService testSectionService;

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.setAllowedFields(ALLOWED_FIELDS);
    }

    @GetMapping(value = { "/UnifiedSystemUserMenu", "/SearchUnifiedSystemUserMenu" })
    public UnifiedSystemUserMenuForm showUnifiedSystemUserMenu(HttpServletRequest request)
            throws IllegalAccessException, InvocationTargetException, NoSuchMethodException {
        UnifiedSystemUserMenuForm form = new UnifiedSystemUserMenuForm();

        form.setFormAction("UnifiedSystemUserMenu");
        List<IdValuePair> testSections = DisplayListService.getInstance().getList(ListType.TEST_SECTION_ACTIVE);
        form.setTestSections(testSectionService.filterUserCreatedTestSections(testSections));
        String forward = performMenuAction(form, request);
        // request.setAttribute(IActionConstants.FORM_NAME, "unifiedSystemUserMenu");
        // request.setAttribute(IActionConstants.MENU_PAGE_INSTRUCTION,
        // "user.select.instruction");
        // request.setAttribute(IActionConstants.MENU_OBJECT_TO_ADD,
        // "label.button.new.user");
        // request.setAttribute(IActionConstants.APPLY_FILTER, "true");
        if (FWD_FAIL.equals(forward)) {
            Errors errors = new BaseErrors();
            errors.reject("error.generic");
            // redirectAttributes.addFlashAttribute(Constants.REQUEST_ERRORS, errors);
            // return findForward(FWD_FAIL, form);
            // result.addError(errors);
            return form;
        }
        // else {
        // return findForward(forward, form);
        // }

        return form;
    }

    @Override
    protected List<UnifiedSystemUser> createMenuList(AdminOptionMenuForm<UnifiedSystemUser> form,
            HttpServletRequest request) {
        List<SystemUser> systemUsers = new ArrayList<>();

        int startingRecNo = this.getCurrentStartingRecNo(request);

        systemUsers = systemUserService.getAll().stream().filter(user -> request.getParameter("searchString") == null
                || java.util.stream.Stream.of(user.getLoginName(), user.getFirstName(), user.getLastName())
                        .anyMatch(value -> value != null && value.toLowerCase(java.util.Locale.ROOT)
                                .contains(request.getParameter("searchString").toLowerCase(java.util.Locale.ROOT))))
                .sorted(java.util.Comparator.comparing(SystemUser::getLoginName,
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        List<UnifiedSystemUser> unifiedUsers = getUnifiedUsers(systemUsers);

        String status = request.getParameter("status");
        if (status == null || status.isBlank())
            status = "active";
        if (!java.util.Set.of("active", "inactive", "all").contains(status))
            throw new IllegalArgumentException("record.lifecycle.invalidState");
        final String selectedStatus = status;
        unifiedUsers = unifiedUsers.stream()
                .filter(user -> "all".equals(selectedStatus)
                        || ("active".equals(selectedStatus) == YES.equalsIgnoreCase(user.getActive())))
                .collect(Collectors.toList());
        if (StringUtils.contains(request.getParameter("filter"), "isAdmin"))
            unifiedUsers = unifiedSystemUserService.filterAdministrators(unifiedUsers);
        if (StringUtils.isNotEmpty(request.getParameter("roleFilter"))) {
            request.setAttribute(IActionConstants.FILTER_ROLE, request.getParameter("roleFilter").toString());
            unifiedUsers = filterUnifiedUsersByLabUnitRole(unifiedUsers, request.getParameter("roleFilter"));
        }

        request.setAttribute("menuDefinition", "UnifiedSystemUserMenuDefinition");

        request.setAttribute(MENU_FROM_RECORD, String.valueOf(startingRecNo));

        startingRecNo = unifiedUsers.isEmpty() ? 0 : 1;
        int endingRecNo = unifiedUsers.size();
        request.setAttribute(MENU_FROM_RECORD, String.valueOf(startingRecNo));
        request.setAttribute(MENU_TO_RECORD, String.valueOf(endingRecNo));
        request.setAttribute(MENU_TOTAL_RECORDS, String.valueOf(unifiedUsers.size()));

        request.setAttribute(MENU_SEARCH_BY_TABLE_COLUMN, "user.userSearch");

        if (YES.equals(request.getParameter("search"))) {
            request.setAttribute(IN_MENU_SELECT_LIST_HEADER_SEARCH, "true");
        }

        form.setToRecordCount(String.valueOf(endingRecNo));
        form.setFromRecordCount(String.valueOf(startingRecNo));
        form.setTotalRecordCount(String.valueOf(unifiedUsers.size()));

        return unifiedUsers;
    }

    private List<UnifiedSystemUser> filterUnifiedUsersByLabUnitRole(List<UnifiedSystemUser> users, String labUnit) {
        List<UnifiedSystemUser> unifiedUsers = new ArrayList<>();
        List<UserLabUnitRoles> allLabUnitRoles = userService.getAllUserLabUnitRoles();
        List<Integer> systemUserIds = new ArrayList<>();
        if (allLabUnitRoles != null && allLabUnitRoles.size() > 0) {
            for (UserLabUnitRoles userRoles : allLabUnitRoles) {
                for (LabUnitRoleMap roleMap : userRoles.getLabUnitRoleMap()) {
                    if (roleMap.getLabUnit().trim().equals(labUnit.trim())) {
                        systemUserIds.add(userRoles.getId());
                        break;
                    }
                }
            }
            for (UnifiedSystemUser user : users) {
                if (systemUserIds.contains(Integer.valueOf(user.getSystemUserId()))) {
                    unifiedUsers.add(user);
                }
            }
        }
        return unifiedUsers;
    }

    private List<UnifiedSystemUser> getUnifiedUsers(List<SystemUser> systemUsers) {

        List<UnifiedSystemUser> unifiedUsers = new ArrayList<>();

        List<LoginUser> loginUsers = loginService.getAll();

        HashMap<String, LoginUser> loginMap = createLoginMap(loginUsers);

        for (SystemUser user : systemUsers) {
            UnifiedSystemUser unifiedUser = createUnifiedSystemUser(loginMap, user);
            unifiedUsers.add(unifiedUser);
        }

        return unifiedUsers;
    }

    private UnifiedSystemUser createUnifiedSystemUser(HashMap<String, LoginUser> loginMap, SystemUser user) {

        UnifiedSystemUser unifiedUser = new UnifiedSystemUser();
        unifiedUser.setFirstName(user.getFirstName());
        unifiedUser.setLastName(user.getLastName());
        unifiedUser.setLoginName(user.getLoginName());
        unifiedUser.setSystemUserId(user.getId());
        unifiedUser.setActive(user.getIsActive());

        LoginUser login = loginMap.get(user.getLoginName());

        if (login != null) {
            unifiedUser.setExpDate(DateUtil.formatDateAsText(login.getPasswordExpiredDate()));
            unifiedUser.setDisabled(login.getAccountDisabled());
            unifiedUser.setLocked(login.getAccountLocked());
            unifiedUser.setTimeout(login.getUserTimeOut());
            unifiedUser.setLoginUserId(Integer.toString(login.getId()));
        }
        return unifiedUser;
    }

    private HashMap<String, LoginUser> createLoginMap(List<LoginUser> loginUsers) {
        HashMap<String, LoginUser> loginMap = new HashMap<>();

        for (LoginUser login : loginUsers) {
            loginMap.put(login.getLoginName(), login);
        }
        return loginMap;
    }

    @Override
    protected String getDeactivateDisabled() {
        return "false";
    }

    @Override
    protected int getPageSize() {
        return Integer.parseInt(ConfigurationProperties.getInstance().getPropertyValue("page.defaultPageSize"));
    }

    @PostMapping(value = "/DeleteUnifiedSystemUser")
    public String showDeleteUnifiedSystemUser(HttpServletRequest request, @RequestBody UnifiedSystemUserMenuForm form,
            BindingResult result) {
        if (result.hasErrors()) {
            saveErrors(result);
            return findForward(FWD_FAIL_DELETE);
        }
        if (form.getSelectedIDs() == null || form.getSelectedIDs().size() != 1) {
            throw new IllegalArgumentException("record.lifecycle.selectOne");
        }
        String id = UnifiedSystemUser.getSystemUserIDFromCombinedID(form.getSelectedIDs().get(0));
        recordLifecycleService.deactivate(id, form.getReason(), getSysUserId(request));
        return FWD_SUCCESS_DELETE;
    }

    @Override
    protected String findLocalForward(String forward) {
        if (FWD_SUCCESS.equals(forward)) {
            return "userMasterListsPageDefinition";
        } else if (FWD_FAIL.equals(forward)) {
            return "redirect:/MasterListsPage";
        } else if (FWD_SUCCESS_DELETE.equals(forward)) {
            return "redirect:/UnifiedSystemUserMenu";
        } else if (FWD_FAIL_DELETE.equals(forward)) {
            return "redirect:/UnifiedSystemUserMenu";
        } else {
            return "PageNotFound";
        }
    }

    @Override
    protected String getPageTitleKey() {
        return "unifiedSystemUser.browser.title";
    }

    @Override
    protected String getPageSubtitleKey() {
        return "unifiedSystemUser.browser.title";
    }
}
