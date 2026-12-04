package org.openelisglobal.patient.service;

import java.sql.Timestamp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.openelisglobal.patient.dao.PatientsWithoutOrdersDAO;
import org.openelisglobal.patient.form.PatientWithoutOrderRow;
import org.openelisglobal.patient.form.PatientsWithoutOrdersPage;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PatientsWithoutOrdersServiceImpl implements PatientsWithoutOrdersService {
    private final PatientsWithoutOrdersDAO dao;
    private final PatientAuthorizationService authorization;

    public PatientsWithoutOrdersServiceImpl(PatientsWithoutOrdersDAO dao, PatientAuthorizationService authorization) {
        this.dao = dao;
        this.authorization = authorization;
    }

    @Override
    public boolean canView(String userId) {
        // This is registration/demographics access, independent of analyses or units.
        return authorization.hasPermission(userId, "read");
    }

    private void requireAccess(String userId) {
        if (!canView(userId))
            throw new AccessDeniedException("User cannot read patient registrations");
    }

    @Override
    public long countPatients(String userId) {
        requireAccess(userId);
        return dao.countPatients();
    }

    @Override
    public PatientsWithoutOrdersPage getPatients(String userId, int page, int pageSize) {
        requireAccess(userId);
        if (page < 1 || pageSize < 1 || pageSize > 100 || (long) (page - 1) * pageSize > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid dashboard pagination");
        List<String> ids = dao.findPatients((page - 1) * pageSize, pageSize);
        Map<String, Object[]> prefixes = dao.findPrefixes(ids).stream()
                .collect(Collectors.toMap(row -> row[0].toString(), row -> row));
        List<Object[]> auditActors = dao.findAuditActors(ids);
        List<String> userIds = Stream
                .concat(prefixes.values().stream().map(row -> row[2]), auditActors.stream().map(row -> row[1]))
                .filter(Objects::nonNull).map(Object::toString).filter(StringUtils::isNumeric).distinct().toList();
        Map<String, String> usernames = dao.findUsernames(userIds).stream()
                .collect(Collectors.toMap(row -> row[0].toString(), row -> (String) row[1]));
        Map<String, Object[]> latestActors = new HashMap<>();
        collectLatest(latestActors, auditActors.stream()
                .map(row -> new Object[] { row[0],
                        StringUtils.defaultIfBlank(usernames.get(String.valueOf(row[1])), (String) row[2]), row[3] })
                .toList());
        collectLatest(latestActors, dao.findLegacyActors(ids));
        List<PatientWithoutOrderRow> rows = ids.stream().map(id -> {
            Object[] actor = latestActors.get(id);
            Object[] prefix = prefixes.get(id);
            String creator = prefix == null ? "" : usernames.get(String.valueOf(prefix[2]));
            return new PatientWithoutOrderRow(id, prefix == null || prefix[1] == null ? "" : prefix[1].toString(),
                    StringUtils.defaultString(actor == null ? creator : (String) actor[1]));
        }).toList();
        return new PatientsWithoutOrdersPage(rows, dao.countPatients());
    }

    private void collectLatest(Map<String, Object[]> latest, List<Object[]> candidates) {
        for (Object[] candidate : candidates) {
            if (StringUtils.isBlank((String) candidate[1]) || candidate[2] == null)
                continue;
            Object[] previous = latest.get((String) candidate[0]);
            if (previous == null || ((Timestamp) candidate[2]).after((Timestamp) previous[2]))
                latest.put((String) candidate[0], candidate);
        }
    }
}
