package org.openelisglobal.recordlifecycle.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.util.*;
import org.openelisglobal.audittrail.dao.AuditEventDAO;
import org.openelisglobal.audittrail.valueholder.AuditEvent;
import org.openelisglobal.authorization.service.ModuleAuthorizationService;
import org.openelisglobal.common.constants.SystemPermission;
import org.openelisglobal.login.service.LoginUserService;
import org.openelisglobal.recordlifecycle.dao.*;
import org.openelisglobal.recordlifecycle.form.*;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;
import org.openelisglobal.security.service.UserPermissionService;
import org.openelisglobal.systemuser.service.SystemUserService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RecordLifecycleServiceImpl implements RecordLifecycleService {
    private final RecordLifecycleDAO dao;
    private final ModuleAuthorizationService permissions;
    private final UserPermissionService legacy;
    private final SystemUserService users;
    private final LoginUserService logins;
    private final AuditEventDAO audit;
    private final ObjectMapper json = new ObjectMapper();

    public RecordLifecycleServiceImpl(RecordLifecycleDAO dao, ModuleAuthorizationService permissions,
            UserPermissionService legacy, SystemUserService users, LoginUserService logins, AuditEventDAO audit) {
        this.dao = dao;
        this.permissions = permissions;
        this.legacy = legacy;
        this.users = users;
        this.logins = logins;
        this.audit = audit;
    }

    private boolean allowed(String actor, String module, String action) {
        if (actor == null)
            return false;
        var account = users.getUserById(actor);
        if (account == null || !"Y".equalsIgnoreCase(account.getIsActive()))
            return false;
        if (legacy.hasPermission(actor, SystemPermission.GLOBAL_ADMIN))
            return true;
        var decision = permissions.getAuthorization(actor, module, action);
        return decision.allowed() && (decision.allLabUnits()
                || "patients".equals(module) && "delete".equals(action) && !decision.labUnitIds().isEmpty());
    }

    private void requirePatientScope(String actor, DeletionScope scope) {
        if (legacy.hasPermission(actor, SystemPermission.GLOBAL_ADMIN))
            return;
        var decision = permissions.getAuthorization(actor, "patients", "delete");
        if (!decision.allowed() || !decision.allLabUnits()
                && (scope.unscopedClinicalData || !scope.labUnitIds.stream().allMatch(decision::appliesToLabUnit)))
            throw new AccessDeniedException("record.lifecycle.forbidden");
    }

    private void require(String actor, String module, String action) {
        if (!allowed(actor, module, action))
            throw new AccessDeniedException("record.lifecycle.forbidden");
    }

    private void reason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 2000)
            throw new IllegalArgumentException("record.lifecycle.reasonRequired");
    }

    private void confirmation(LifecycleAction action) {
        if (action == null)
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
        reason(action.reason());
        if (!action.confirmed())
            throw new IllegalArgumentException("record.lifecycle.confirmRequired");
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Boolean> access(String actor) {
        return Map.of("manageUsers", allowed(actor, "administration", "manage"), "deleteUser",
                allowed(actor, "administration", "delete-user"), "deactivateUser",
                allowed(actor, "administration", "deactivate-user"), "deletePatient",
                allowed(actor, "patients", "delete"), "followUpDeletions", canFollowUpDeletions(actor));
    }

    @Override
    @Transactional(readOnly = true)
    public DeletionPreview preview(String type, String id, String actor) {
        validateTarget(type, id);
        boolean user = type.equals("user");
        if (user) {
            if (!allowed(actor, "administration", "delete-user")
                    && !allowed(actor, "administration", "deactivate-user"))
                throw new AccessDeniedException("record.lifecycle.forbidden");
        } else if (!allowed(actor, "patients", "delete"))
            throw new AccessDeniedException("record.lifecycle.forbidden");
        var scope = user ? dao.userScope(id, false) : dao.patientScope(id, false);
        if (!user)
            requirePatientScope(actor, scope);
        if (user && protectedUser(id, actor))
            scope.blockers.add("record.lifecycle.protectedUser");
        return new DeletionPreview(type, id, scope.counts(),
                user && !scope.blockers.isEmpty() ? List.of(
                        protectedUser(id, actor) ? "record.lifecycle.protectedUser" : "record.lifecycle.activityFound")
                        : scope.blockers,
                scope.clinicalData, scope.fingerprint, scope.externalTasks,
                allowed(actor, user ? "administration" : "patients", user ? "delete-user" : "delete"),
                user && allowed(actor, "administration", "deactivate-user") && !protectedUser(id, actor));
    }

    private void validateTarget(String type, String id) {
        if (!Set.of("user", "patient").contains(type) || id == null || !id.matches("[1-9][0-9]*"))
            throw new IllegalArgumentException("record.lifecycle.invalidTarget");
    }

    private boolean protectedUser(String id, String actor) {
        var user = users.getUserById(id);
        if (user == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        return id.equals(actor) || id.equals("1") || "admin".equalsIgnoreCase(user.getLoginName()) || logins
                .getMatch("loginName", user.getLoginName()).map(l -> "Y".equalsIgnoreCase(l.getIsAdmin())).orElse(false)
                || legacy.hasPermission(id, SystemPermission.GLOBAL_ADMIN);
    }

    private void stale(String expected, DeletionScope scope) {
        if (!Objects.equals(expected, scope.fingerprint))
            throw new IllegalStateException("record.lifecycle.stalePreview");
        if (!scope.blockers.isEmpty())
            throw new IllegalStateException("record.lifecycle.blocked");
    }

    @Override
    public Map<String, Object> execute(String type, String id, LifecycleAction action, String actor) {
        validateTarget(type, id);
        confirmation(action);
        require(actor, type.equals("user") ? "administration" : "patients",
                type.equals("user") ? "delete-user" : "delete");
        if (type.equals("user")) {
            if (protectedUser(id, actor))
                throw new IllegalStateException("record.lifecycle.protectedUser");
            var scope = dao.userScope(id, true);
            stale(action.fingerprint(), scope);
            var deletion = new RecordDeletionRequest();
            deletion.setId(UUID.randomUUID().toString());
            deletion.setTargetType("user");
            deletion.setTargetId(id);
            deletion.setReason(action.reason().trim());
            deletion.setRequestedBy(actor);
            deletion.setStatus("COMPLETED");
            deletion.setManifest(serialize(Map.of("SystemUser", List.of(id))));
            deletion.setFingerprint("login:" + users.getUserById(id).getLoginName().toLowerCase(Locale.ROOT));
            deletion.setExternalTasks("[]");
            deletion.setCreatedAt(new Timestamp(System.currentTimeMillis()));
            deletion.setCompletedAt(deletion.getCreatedAt());
            dao.saveRequest(deletion);
            dao.deleteUnusedUser(id, actor);
            receipt("UserDeletion", id, action.reason(), actor);
            return Map.of("status", "DELETED");
        }
        var scope = dao.patientScope(id, true);
        requirePatientScope(actor, scope);
        stale(action.fingerprint(), scope);
        var request = newRequest(id, action.reason(), scope, actor, "EXECUTING");
        // One authorized actor executes the reviewed manifest, including clinical
        // history.
        dao.saveRequest(request);
        purge(request, scope, actor);
        return Map.of("status", request.getStatus(), "requestId", request.getId());
    }

    @Override
    public void deactivate(String id, String reason, String actor) {
        validateTarget("user", id);
        require(actor, "administration", "deactivate-user");
        reason(reason);
        if (protectedUser(id, actor))
            throw new IllegalStateException("record.lifecycle.protectedUser");
        dao.deactivateUser(id, actor);
        receipt("UserDeactivation", id, reason, actor);
    }

    private RecordDeletionRequest newRequest(String id, String reason, DeletionScope scope, String actor,
            String status) {
        var request = new RecordDeletionRequest();
        request.setId(UUID.randomUUID().toString());
        request.setTargetType("patient");
        request.setTargetId(id);
        request.setReason(reason.trim());
        request.setRequestedBy(actor);
        request.setStatus(status);
        request.setClinicalData(scope.clinicalData);
        request.setExecutionMode("DIRECT");
        request.setFingerprint(scope.fingerprint);
        request.setManifest(serialize(scope.ids));
        request.setExternalTasks(serialize(scope.externalTasks));
        request.setCreatedAt(new Timestamp(System.currentTimeMillis()));
        return request;
    }

    private RecordDeletionRequest request(String id) {
        var request = dao.getRequest(id, true);
        if (request == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        return request;
    }

    private void purge(RecordDeletionRequest request, DeletionScope scope, String actor) {
        dao.purgePatient(request.getTargetId(), scope, request);
        request.setStatus(scope.externalTasks.isEmpty() ? "COMPLETED" : "EXTERNAL_PENDING");
        request.setCompletedAt(new Timestamp(System.currentTimeMillis()));
        dao.saveRequest(request);
        receipt("PatientDeletion", request.getTargetId(), request.getReason(), actor);
    }

    private boolean canFollowUpDeletions(String actor) {
        return allowed(actor, "patients", "delete") && (legacy.hasPermission(actor, SystemPermission.GLOBAL_ADMIN)
                || permissions.getAuthorization(actor, "patients", "delete").allLabUnits());
    }

    private void requireExternalFollowUp(String actor) {
        if (!canFollowUpDeletions(actor))
            throw new AccessDeniedException("record.lifecycle.forbidden");
    }

    @Override
    public void resolveExternal(String id, LifecycleAction action, String actor) {
        requireExternalFollowUp(actor);
        confirmation(action);
        var request = request(id);
        if (!request.getStatus().equals("EXTERNAL_PENDING"))
            throw new IllegalStateException("record.lifecycle.invalidState");
        request.setExternalResolution(action.reason().trim());
        request.setStatus("COMPLETED");
        dao.saveRequest(request);
        receipt("PatientDeletionExternalResolution", request.getTargetId(), action.reason(), actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> externalFollowUp(String actor) {
        requireExternalFollowUp(actor);
        return dao.externalFollowUpRecords().stream().map(r -> {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", r.getId());
            view.put("targetId", r.getTargetId());
            view.put("reason", r.getReason());
            view.put("requestedBy", r.getRequestedBy());
            view.put("status", r.getStatus());
            view.put("fingerprint", r.getFingerprint());
            view.put("externalTasks", parse(r.getExternalTasks()));
            Map<String, List<String>> manifest = parseManifest(r.getManifest());
            Map<String, Integer> counts = new TreeMap<>();
            manifest.forEach((k, v) -> counts.put(k, v.size()));
            view.put("counts", counts);
            view.put("canResolve", allowed(actor, "patients", "delete"));
            return view;
        }).toList();
    }

    private void receipt(String entity, String id, String reason, String actor) {
        var event = new AuditEvent();
        event.setId(UUID.randomUUID().toString());
        event.setOperationId(event.getId());
        event.setModule(entity.startsWith("User") ? "systemuser" : "patient");
        event.setEntityName(entity);
        event.setEntityId(id);
        event.setAction("D");
        event.setField("reason");
        event.setNewValue(reason.trim());
        event.setActorId(actor);
        event.setActorSource("USER");
        event.setOccurredAt(new Timestamp(System.currentTimeMillis()));
        event.setSource("/rest/record-lifecycle");
        audit.insert(event);
    }

    private String serialize(Object object) {
        try {
            return json.writeValueAsString(object);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Object parse(String value) {
        try {
            return json.readValue(value, Object.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, List<String>> parseManifest(String value) {
        try {
            return json.readValue(value, new TypeReference<Map<String, List<String>>>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
