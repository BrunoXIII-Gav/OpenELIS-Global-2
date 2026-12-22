package org.openelisglobal.recordlifecycle.dao;

import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.hibernate.type.EntityType;
import org.hibernate.type.Type;
import org.openelisglobal.common.util.NumericStringIdQuery;
import org.openelisglobal.recordlifecycle.valueholder.RecordDeletionRequest;
import org.openelisglobal.recordlifecycle.valueholder.RetiredPatientCode;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Scoped ORM graph. Catalogs and other patients are never cascade-deleted. */
@Repository
@Transactional
public class RecordLifecycleDAOImpl extends org.openelisglobal.common.daoimpl.BaseDAOImpl<RecordDeletionRequest, String>
        implements RecordLifecycleDAO {
    public RecordLifecycleDAOImpl() {
        super(RecordDeletionRequest.class);
    }

    private static final Set<String> CLINICAL = Set.of("Patient", "AnalysisValidationApproval", "AnalysisTubeUsage",
            "AnalysisTubeLabel", "AnalysisAdditionalFieldValue", "AnalysisAdditionalFieldFile",
            "SampleItemAdditionalFieldValue", "SampleOrderAdditionalFieldFile", "SampleOrderAdditionalFieldValue",
            "PatientAdditionalFieldValue", "SampleStorageMovement", "SampleStorageAssignment", "ReferralResult",
            "ReferringTestResult", "Referral", "ResultInventory", "ResultSignature", "AnalysisQaEventAction",
            "AnalysisQaEvent", "SampleQaEventAction", "SampleQaEvent", "NceSpecimen", "NceActionLog", "NcEvent", "Note",
            "ObservationHistory", "SampleCugReservation", "SampleProject", "SampleOrganization", "SampleHuman",
            "SampleNewborn", "SampleEnvironmental", "SamplePdf", "SampleItemAliquotRelationship", "AnalyzerResults",
            "SampleRequester", "DocumentTrack", "ReportExternalExport", "ReportExternalImport", "PatientIdentity",
            "PatientContact", "PatientPatientType", "PatientRelation", "PatientPhoto", "PatientMergeAudit",
            "QaObservation", "Analysis", "Result", "ResultFile", "SampleItem", "Sample", "ElectronicOrder",
            "PatientCugPrefix", "OrderLifecycleEvent", "SampleLifecycleEvent", "ResultLifecycleEvent",
            "ResultCalculation", "InventoryUsage", "SampleAdditionalField", "AnalysisNotificationConfig",
            "NotificationConfigOption", "NoteBookSample", "ClientResultsViewBean", "ProgramSample", "PathologySample",
            "CytologySample", "ImmunohistochemistrySample", "PathologyBlock", "PathologySlide", "PathologyRequest",
            "PathologyTechnique", "PathologyConclusion", "PathologyReport", "CytologySlide", "CytologySpecimenAdequacy",
            "CytologyDiagnosis", "CytologyDiagnosisCategoryResultsMap", "CytologyReport",
            "ImmunohistochemistrySampleReport");
    // Legacy derived views are not stored clinical records and may not be
    // installed.
    // Their underlying patient/sample/result rows remain covered by the normal
    // graph.
    private static final Set<String> DERIVED_VIEWS = Set.of("SampleTracking");
    private static final Set<String> PROVISIONING = Set.of("LoginUser", "UserRole", "LabUnitRoleMap",
            "SystemUserModule", "SystemUserSection", "UserLabUnitRoles");
    private static final Map<String, String> SCALAR_TARGETS = Map.ofEntries(Map.entry("patientid", "Patient"),
            Map.entry("patient_id", "Patient"), Map.entry("pat_id", "Patient"), Map.entry("pat_id_source", "Patient"),
            Map.entry("primary_patient_id", "Patient"), Map.entry("merged_patient_id", "Patient"),
            Map.entry("merged_into_patient_id", "Patient"), Map.entry("patient_id_source", "Patient"),
            Map.entry("sample_id", "Sample"), Map.entry("samp_id", "Sample"), Map.entry("sample_item_id", "SampleItem"),
            Map.entry("sampleitem_id", "SampleItem"), Map.entry("sampitem_id", "SampleItem"),
            Map.entry("parent_sample_item_id", "SampleItem"), Map.entry("child_sample_item_id", "SampleItem"),
            Map.entry("analysis_id", "Analysis"), Map.entry("parent_analysis_id", "Analysis"),
            Map.entry("amends_analysis_id", "Analysis"), Map.entry("repeat_of_analysis_id", "Analysis"),
            Map.entry("result_id", "Result"), Map.entry("sample_qaevent_id", "SampleQaEvent"),
            Map.entry("analysis_qaevent_id", "AnalysisQaEvent"), Map.entry("replacement_analysis_id", "Analysis"),
            Map.entry("root_sample_item_id", "SampleItem"));
    // These are definitions scoped to sample TYPES, not patient orders. Numeric ID
    // coincidence must never turn a catalog rule into patient-owned data.
    private static final Set<String> SAMPLE_TYPE_RULES = Set.of("Calculation", "Operation", "ReflexRuleAction",
            "ReflexRuleCondition");
    private static final Map<String, Set<String>> OWNED_PROPERTIES = Map.of("PathologySample",
            Set.of("blocks", "slides", "requests", "techniques", "conclusions", "reports"), "CytologySample",
            Set.of("slides", "specimenAdequacy", "diagnosis", "reports"), "CytologyDiagnosis",
            Set.of("diagnosisResultsMaps"), "ImmunohistochemistrySample", Set.of("reports"),
            "AnalysisNotificationConfig", Set.of("options"));

    private Map<String, AbstractEntityPersister> mappings() {
        Map<String, AbstractEntityPersister> result = new TreeMap<>();
        var factory = entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class);
        factory.getMetamodel().entityPersisters().values().forEach(p -> {
            if (p instanceof AbstractEntityPersister a && !DERIVED_VIEWS.contains(a.getMappedClass().getSimpleName()))
                result.put(a.getMappedClass().getSimpleName(), a);
        });
        return result;
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static String clean(String name) {
        return name.replace("\"", "").toLowerCase(Locale.ROOT);
    }

    private String target(AbstractEntityPersister p, String property) {
        Type type = p.getPropertyType(property);
        if (p.getMappedClass().getSimpleName().equals("InventoryUsage") && property.equals("testResultId"))
            return "Result";
        if (SAMPLE_TYPE_RULES.contains(p.getMappedClass().getSimpleName()) && property.equals("sampleId"))
            return null;
        if (type instanceof EntityType relation)
            return simple(relation.getAssociatedEntityName());
        if (type.isCollectionType() || type.isComponentType())
            return null;
        String[] columns = p.getPropertyColumnNames(property);
        return columns.length == 1 ? SCALAR_TARGETS.get(clean(columns[0])) : null;
    }

    private List<?> matching(AbstractEntityPersister p, String property, Collection<String> ids) {
        if (ids.isEmpty())
            return List.of();
        Type type = p.getPropertyType(property);
        String path = property;
        if (type instanceof EntityType)
            path += ".id";
        // Cast only the parameter values, never the indexed database column.
        Type binding = type instanceof EntityType ? mappings().get(target(p, property)).getIdentifierType() : type;
        boolean numeric = binding instanceof org.hibernate.type.CustomType custom && custom
                .getUserType() instanceof org.openelisglobal.hibernate.resources.usertype.LIMSStringNumberUserType;
        List<Object> values = ids.stream().filter(id -> !numeric || id.matches("[0-9]+"))
                .map(id -> convert(binding, id)).toList();
        if (values.isEmpty())
            return List.of();
        var query = entityManager.createQuery("from " + p.getEntityName() + " e where e." + path + " in (:ids)");
        query.unwrap(org.hibernate.query.Query.class).setParameterList("ids", values, binding);
        return query.getResultList();
    }

    private Object convert(Type type, String id) {
        Class<?> javaType = type.getReturnedClass();
        if (javaType == Integer.class || javaType == int.class)
            return Integer.valueOf(id);
        if (javaType == Long.class || javaType == long.class)
            return Long.valueOf(id);
        return id;
    }

    private Object find(AbstractEntityPersister p, String id, boolean lock) {
        Object row = entityManager.find(p.getMappedClass(), convert(p.getIdentifierType(), id));
        if (row != null && lock)
            entityManager.refresh(row, LockModeType.PESSIMISTIC_WRITE);
        return row;
    }

    private String id(AbstractEntityPersister p, Object row) {
        Object key = entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(row);
        if (p.getIdentifierType() instanceof org.hibernate.type.ComponentType component) {
            Map<String, String> values = new TreeMap<>();
            Object[] parts = component.getPropertyValues(key, org.hibernate.EntityMode.POJO);
            String[] names = component.getPropertyNames();
            for (int i = 0; i < names.length; i++)
                values.put(names[i], String.valueOf(parts[i]));
            return new org.json.JSONObject(values).toString();
        }
        return String.valueOf(key);
    }

    private void add(Map<String, LinkedHashMap<String, Object>> rows, AbstractEntityPersister p, Object row) {
        var actual = mappings().get(org.hibernate.Hibernate.getClass(row).getSimpleName());
        if (actual == null)
            throw new IllegalStateException("Unmapped clinical entity");
        rows.computeIfAbsent(actual.getMappedClass().getSimpleName(), k -> new LinkedHashMap<>()).put(id(actual, row),
                row);
    }

    @Override
    public DeletionScope patientScope(String patientId, boolean lock) {
        var metadata = mappings();
        var patientMapping = metadata.get("Patient");
        Object patient = find(patientMapping, patientId, lock);
        if (patient == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        Map<String, LinkedHashMap<String, Object>> rows = new TreeMap<>();
        add(rows, patientMapping, patient);
        DeletionScope scope = new DeletionScope();
        var identity = patientMapping.getPropertyValue(patient, "person");
        if (identity != null && "UNKNOWN_".equals(metadata.get("Person").getPropertyValue(identity, "lastName")))
            scope.blockers.add("record.lifecycle.protectedPatient");
        // SampleHuman contains scalar sample IDs: follow ownership forward once.
        var human = metadata.get("SampleHuman");
        for (Object row : matching(human, "patientId", List.of(patientId))) {
            add(rows, human, row);
            Object sampleId = human.getPropertyValue(row, "sampleId");
            Object sample = sampleId == null ? null : find(metadata.get("Sample"), sampleId.toString(), lock);
            if (sample != null)
                add(rows, metadata.get("Sample"), sample);
        }
        // Rows keyed by accession rather than an internal FK.
        if (rows.containsKey("Sample")) {
            List<String> accessions = rows.get("Sample").values().stream()
                    .map(r -> metadata.get("Sample").getPropertyValue(r, "accessionNumber")).filter(Objects::nonNull)
                    .map(Object::toString).toList();
            for (String entity : CLINICAL) {
                var p = metadata.get(entity);
                if (p == null || entity.equals("Sample"))
                    continue;
                for (String property : p.getPropertyNames())
                    if (property.equals("accessionNumber") && !accessions.isEmpty())
                        for (Object row : matching(p, property, accessions))
                            add(rows, p, row);
            }
        }
        // Expand only children of the patient's own graph. A cross-patient link blocks
        // deletion.
        boolean changed;
        do {
            int before = rows.values().stream().mapToInt(Map::size).sum();
            for (var entry : metadata.entrySet()) {
                String entity = entry.getKey();
                if (!CLINICAL.contains(entity) || entity.equals("Patient"))
                    continue;
                var p = entry.getValue();
                for (String property : p.getPropertyNames()) {
                    String target = target(p, property);
                    if (target == null || !rows.containsKey(target))
                        continue;
                    for (Object row : matching(p, property, new ArrayList<>(rows.get(target).keySet())))
                        add(rows, p, row);
                }
            }
            for (var owner : new ArrayList<>(rows.entrySet())) {
                var p = metadata.get(owner.getKey());
                for (String property : OWNED_PROPERTIES.getOrDefault(owner.getKey(), Set.of())) {
                    for (Object row : new ArrayList<>(owner.getValue().values())) {
                        Object value = p.getPropertyValue(row, property);
                        if (value instanceof Collection<?> children) {
                            for (Object child : children)
                                add(rows, metadata.get(org.hibernate.Hibernate.getClass(child).getSimpleName()), child);
                        } else if (value != null)
                            add(rows, metadata.get(org.hibernate.Hibernate.getClass(value).getSimpleName()), value);
                    }
                }
            }
            if (rows.containsKey("Result")) {
                var q = entityManager.createQuery(
                        "select distinct c from ResultCalculation c join c.testResultMap v where v in (:ids)");
                q.setParameter("ids", rows.get("Result").keySet().stream().map(Integer::valueOf).toList());
                for (Object row : q.getResultList())
                    add(rows, metadata.get("ResultCalculation"), row);
            }
            // ResultFile is owned through Analysis, rather than a reverse FK.
            if (rows.containsKey("Analysis"))
                for (Object analysis : new ArrayList<>(rows.get("Analysis").values())) {
                    Object file = metadata.get("Analysis").getPropertyValue(analysis, "resultFile");
                    if (file != null)
                        add(rows, metadata.get("ResultFile"), file);
                }
            changed = before != rows.values().stream().mapToInt(Map::size).sum();
        } while (changed);
        // Do not silently absorb another patient's samples through reflex/aliquot
        // links.
        if (rows.containsKey("Sample"))
            for (Object row : matching(human, "sampleId", rows.get("Sample").keySet())) {
                Object owner = human.getPropertyValue(row, "patientId");
                if (owner != null && !patientId.equals(owner.toString()))
                    scope.blockers.add("record.lifecycle.sharedClinicalData");
            }
        if (rows.containsKey("Analysis"))
            for (Object row : rows.get("Analysis").values()) {
                Object item = metadata.get("Analysis").getPropertyValue(row, "sampleItem");
                if (item == null || !rows.getOrDefault("SampleItem", new LinkedHashMap<>())
                        .containsKey(id(metadata.get("SampleItem"), item)))
                    scope.blockers.add("record.lifecycle.sharedClinicalData");
            }
        if (rows.containsKey("SampleItem"))
            for (Object row : rows.get("SampleItem").values()) {
                Object sample = metadata.get("SampleItem").getPropertyValue(row, "sample");
                if (sample == null || !rows.getOrDefault("Sample", new LinkedHashMap<>())
                        .containsKey(id(metadata.get("Sample"), sample)))
                    scope.blockers.add("record.lifecycle.sharedClinicalData");
            }
        // Program inheritance and calculation links must belong to this same patient.
        for (var entry : rows.entrySet())
            for (Object row : entry.getValue().values()) {
                if (row instanceof org.openelisglobal.program.valueholder.ProgramSample program
                        && (program.getSample() == null || !rows.getOrDefault("Sample", new LinkedHashMap<>())
                                .containsKey(program.getSample().getId())))
                    scope.blockers.add("record.lifecycle.sharedClinicalData");
                if (row instanceof org.openelisglobal.testcalculated.valueholder.ResultCalculation calculation) {
                    if (calculation.getPatient() != null && !patientId.equals(calculation.getPatient().getId()))
                        scope.blockers.add("record.lifecycle.sharedClinicalData");
                    if (calculation.getResult() != null && !rows.getOrDefault("Result", new LinkedHashMap<>())
                            .containsKey(calculation.getResult().getId()))
                        scope.blockers.add("record.lifecycle.sharedClinicalData");
                    if (calculation.getTestResultMap() != null
                            && calculation.getTestResultMap().values().stream().anyMatch(id -> !rows
                                    .getOrDefault("Result", new LinkedHashMap<>()).containsKey(id.toString())))
                        scope.blockers.add("record.lifecycle.sharedClinicalData");
                }
            }
        // Shared notification options are configuration, not exclusively owned data.
        if (rows.containsKey("NotificationConfigOption")) {
            var options = rows.get("NotificationConfigOption");
            var shared = new TreeSet<String>();
            for (String owner : List.of("AnalysisNotificationConfig", "TestNotificationConfig")) {
                var q = entityManager
                        .createQuery("select c.id,o.id from " + owner + " c join c.options o where o.id in (:ids)");
                q.setParameter("ids", options.keySet().stream().map(Integer::valueOf).toList());
                for (Object tuple : q.getResultList()) {
                    Object[] link = (Object[]) tuple;
                    if (!rows.getOrDefault(owner, new LinkedHashMap<>()).containsKey(link[0].toString()))
                        shared.add(link[1].toString());
                }
            }
            shared.forEach(options::remove);
            if (options.isEmpty())
                rows.remove("NotificationConfigOption");
            scope.versions.put("SharedNotificationOptions", shared.toString());
        }
        for (Object row : matching(patientMapping, "mergedIntoPatientId", List.of(patientId)))
            if (!patientId.equals(id(patientMapping, row)))
                scope.blockers.add("record.lifecycle.mergedPatientReference");
        // Shared Person records remain. Only an exclusively owned identity is deleted.
        List<Object> people = new ArrayList<>();
        people.add(patientMapping.getPropertyValue(patient, "person"));
        if (rows.containsKey("PatientContact"))
            for (Object contact : rows.get("PatientContact").values())
                people.add(metadata.get("PatientContact").getPropertyValue(contact, "person"));
        for (Object person : people)
            if (person != null) {
                String personId = id(metadata.get("Person"), person);
                boolean shared = false;
                for (var entry : metadata.entrySet()) {
                    var p = entry.getValue();
                    if (entry.getKey().equals("AuditEvent") || entry.getKey().equals("History"))
                        continue;
                    for (String property : p.getPropertyNames()) {
                        if (!"Person".equals(target(p, property)) && !property.equals("linkedProviderPersonId"))
                            continue;
                        for (Object ref : matching(p, property, List.of(personId)))
                            if (!rows.getOrDefault(entry.getKey(), new LinkedHashMap<>()).containsKey(id(p, ref)))
                                shared = true;
                    }
                }
                if (!shared)
                    add(rows, metadata.get("Person"), person);
                else
                    scope.externalTasks.add("record.lifecycle.sharedIdentityRetained");
            }
        if (rows.containsKey("Person")) {
            var addressQuery = entityManager.createQuery("from PersonAddress a where a.compoundId.targetId in (:ids)",
                    org.openelisglobal.address.valueholder.PersonAddress.class);
            var addresses = NumericStringIdQuery.bindMany(addressQuery, "ids", rows.get("Person").keySet())
                    .getResultList();
            var references = entityManager
                    .createQuery("from ReferenceTables r where upper(r.tableName)='PERSON_ADDRESS'",
                            org.openelisglobal.referencetables.valueholder.ReferenceTables.class)
                    .getResultList();
            Set<String> addressIds = addresses.stream()
                    .map(org.openelisglobal.address.valueholder.PersonAddress::getStringId)
                    .collect(java.util.stream.Collectors.toSet());
            if (!addressIds.isEmpty())
                scope.ids.put("PersonAddress", addressIds.stream().sorted().toList());
            addresses.forEach(address -> scope.versions.put("PersonAddress:" + address.getStringId(),
                    address.getType() + ":" + address.getValue()));
            for (var reference : references)
                for (Object history : matching(metadata.get("History"), "referenceTable", List.of(reference.getId()))) {
                    Object referenceId = metadata.get("History").getPropertyValue(history, "referenceId");
                    if (referenceId != null && addressIds.contains(referenceId.toString()))
                        add(rows, metadata.get("History"), history);
                }
        }
        // Resolve legacy polymorphic rows by BOTH reference table and reference ID.
        var tableRows = entityManager.createQuery("from ReferenceTables",
                org.openelisglobal.referencetables.valueholder.ReferenceTables.class).getResultList();
        int beforePolymorphic;
        do {
            beforePolymorphic = rows.values().stream().mapToInt(Map::size).sum();
            for (var entry : new ArrayList<>(rows.entrySet())) {
                var p = metadata.get(entry.getKey());
                String table = clean(p.getTableName()).replace("clinlims.", "");
                for (var reference : tableRows)
                    if (table.equalsIgnoreCase(reference.getTableName())) {
                        for (String entity : List.of("Note", "History", "DocumentTrack")) {
                            var poly = metadata.get(entity);
                            String tableProperty = entity.equals("Note") ? "referenceTableId"
                                    : entity.equals("DocumentTrack") ? "tableId" : "referenceTable";
                            for (Object row : matching(poly, tableProperty, List.of(reference.getId()))) {
                                Object ref = poly.getPropertyValue(row,
                                        entity.equals("DocumentTrack") ? "recordId" : "referenceId");
                                if (ref != null && entry.getValue().containsKey(ref.toString()))
                                    add(rows, poly, row);
                            }
                        }
                    }
            }

            if (rows.containsKey("DocumentTrack"))
                for (Object document : matching(metadata.get("DocumentTrack"), "parent",
                        new ArrayList<>(rows.get("DocumentTrack").keySet())))
                    add(rows, metadata.get("DocumentTrack"), document);
        } while (beforePolymorphic != rows.values().stream().mapToInt(Map::size).sum());
        if (rows.containsKey("DocumentTrack")) {
            var documents = metadata.get("DocumentTrack");
            int previous;
            do {
                previous = rows.get("DocumentTrack").size();
                for (Object document : matching(documents, "parent",
                        new ArrayList<>(rows.get("DocumentTrack").keySet())))
                    add(rows, documents, document);
            } while (previous != rows.get("DocumentTrack").size());
            for (Object document : rows.get("DocumentTrack").values()) {
                Object name = documents.getPropertyValue(document, "documentName");
                if (name != null)
                    scope.externalTasks.add("REPORT " + name);
            }
        }
        // Unknown mapped dependants are blockers, rather than an implicit cascade.
        for (var entry : metadata.entrySet()) {
            String entity = entry.getKey();
            if (rows.containsKey(entity)
                    || Set.of("AuditEvent", "ArchivedAuditEvent", "RecordDeletionRequest", "RetiredPatientCode")
                            .contains(entity))
                continue;
            var p = entry.getValue();
            for (String property : p.getPropertyNames()) {
                String parent = target(p, property);
                if (parent != null && rows.containsKey(parent)
                        && matching(p, property, rows.get(parent).keySet()).stream().anyMatch(row -> {
                            var actual = metadata.get(org.hibernate.Hibernate.getClass(row).getSimpleName());
                            return !rows.getOrDefault(actual.getMappedClass().getSimpleName(), new LinkedHashMap<>())
                                    .containsKey(id(actual, row));
                        }))
                    scope.blockers.add("record.lifecycle.unmappedDependency:" + entity);
            }
        }
        for (var entry : rows.entrySet()) {
            var p = metadata.get(entry.getKey());
            if (lock)
                for (Object row : entry.getValue().values())
                    entityManager.refresh(row, LockModeType.PESSIMISTIC_WRITE);
            for (Object row : entry.getValue().values()) {
                for (String property : p.getPropertyNames())
                    if (property.equals("fhirUuid")) {
                        Object uuid = p.getPropertyValue(row, property);
                        if (uuid != null) {
                            var resources = switch (entry.getKey()) {
                            case "Patient" -> List.of("Patient");
                            case "SampleItem" -> List.of("Specimen");
                            case "Analysis" -> List.of("ServiceRequest", "DiagnosticReport");
                            case "Result" -> List.of("Observation");
                            default -> List.of(entry.getKey());
                            };
                            for (String resource : resources)
                                scope.externalTasks.add("FHIR " + resource + "/" + uuid);
                        }
                    }
            }
        }
        // External deliveries and backups cannot be erased by a database transaction.
        scope.externalTasks.add("record.lifecycle.externalCopiesReview");
        complete(scope, rows, metadata);
        return scope;
    }

    @Override
    public DeletionScope userScope(String userId, boolean lock) {
        var metadata = mappings();
        var user = metadata.get("SystemUser");
        if (find(user, userId, lock) == null)
            throw new IllegalArgumentException("record.lifecycle.notFound");
        DeletionScope scope = new DeletionScope();
        for (var entry : metadata.entrySet()) {
            String entity = entry.getKey();
            var p = entry.getValue();
            if (entity.equals("SystemUser") || PROVISIONING.contains(entity))
                continue;
            for (String property : p.getPropertyNames()) {
                Type type = p.getPropertyType(property);
                if (type.isCollectionType() || type.isComponentType())
                    continue;
                boolean reference = "SystemUser".equals(target(p, property));
                if (!reference && !(type instanceof EntityType)) {
                    String[] columns = p.getPropertyColumnNames(property);
                    reference = Arrays.stream(columns).map(RecordLifecycleDAOImpl::clean)
                            .anyMatch(c -> c.equals("sys_user_id") || c.equals("system_user_id") || c.equals("actor_id")
                                    || c.equals("user_id") || c.endsWith("_user_id") || c.endsWith("_by")
                                    || c.equals("performed_by_user") || c.equals("validated_by")
                                    || c.equals("delivered_by") || c.equals("collector_user_id")
                                    || c.equals("so_send_entry_by") || c.equals("created_by") || c.equals("updated_by")
                                    || c.equals("requested_by") || c.equals("approved_by"));
                }
                if (reference && !matching(p, property, List.of(userId)).isEmpty())
                    scope.blockers.add(entity + "." + property);
            }
        }
        // Only USER fields are references; an unrelated numeric result must not block a
        // new user.
        Map<String, String> definitions = Map.of("AnalysisAdditionalFieldValue", "TestAdditionalFieldDefinition",
                "SampleItemAdditionalFieldValue", "SampleTypeAdditionalFieldDefinition",
                "SampleOrderAdditionalFieldValue", "OrderAdditionalFieldDefinition", "PatientAdditionalFieldValue",
                "PatientAdditionalFieldDefinition");
        for (var definition : definitions.entrySet()) {
            var p = metadata.get(definition.getKey());
            var d = metadata.get(definition.getValue());
            if (p == null || d == null)
                continue;
            for (Object value : matching(p, "fieldValue", List.of(userId))) {
                Object definitionId = p.getPropertyValue(value, "fieldDefinitionId");
                Object field = definitionId == null ? null : find(d, definitionId.toString(), false);
                Object fieldType = field == null ? null : d.getPropertyValue(field, "fieldType");
                if (fieldType != null && Set.of("USER", "SYSTEM_USER_BIOLOGIST_SELECT")
                        .contains(fieldType.toString().toUpperCase(Locale.ROOT)))
                    scope.blockers.add(definition.getKey() + ".fieldValue");
            }
        }
        scope.ids.put("SystemUser", List.of(userId));
        scope.fingerprint = String.join("|", new TreeSet<>(scope.blockers));
        return scope;
    }

    private void complete(DeletionScope scope, Map<String, LinkedHashMap<String, Object>> rows,
            Map<String, AbstractEntityPersister> metadata) {
        if (rows.containsKey("Analysis"))
            for (Object analysis : rows.get("Analysis").values()) {
                var p = metadata.get("Analysis");
                var unit = ((org.openelisglobal.analysis.valueholder.Analysis) analysis).getTestSection();
                if (unit == null)
                    scope.unscopedClinicalData = true;
                else
                    scope.labUnitIds.add(unit.getId());
                if (p.getPropertyValue(analysis, "validationDate") != null
                        || p.getPropertyValue(analysis, "deliveredDate") != null
                        || p.getPropertyValue(analysis, "resultFile") != null
                        || p.getPropertyValue(analysis, "completedDate") != null
                        || p.getPropertyValue(analysis, "releasedDate") != null)
                    scope.clinicalData = true;
            }
        if (List.of("PathologySample", "CytologySample", "ImmunohistochemistrySample").stream()
                .anyMatch(rows::containsKey))
            scope.unscopedClinicalData = true;
        if (rows.containsKey("Result") || rows.containsKey("AnalysisValidationApproval")
                || rows.containsKey("AnalysisAdditionalFieldValue") || rows.containsKey("AnalysisAdditionalFieldFile"))
            scope.clinicalData = true;
        rows.forEach((entity, values) -> {
            scope.ids.put(entity, values.keySet().stream().sorted().toList());
            var p = metadata.get(entity);
            values.forEach((key, row) -> scope.versions.put(entity + ":" + key, rowFingerprint(p, row)));
        });
        try {
            // A fingerprint detects a stale preview; it is not an authorization token.
            var digest = MessageDigest.getInstance("SHA-256");
            scope.fingerprint = HexFormat.of()
                    .formatHex(digest.digest((scope.ids.toString() + scope.versions + scope.clinicalData
                            + scope.labUnitIds + scope.unscopedClinicalData).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String rowFingerprint(AbstractEntityPersister p, Object row) {
        StringBuilder value = new StringBuilder(p.isVersioned() ? String.valueOf(p.getVersion(row)) : "");
        for (String property : p.getPropertyNames()) {
            Object field = p.getPropertyValue(row, property);
            if (field instanceof byte[] bytes)
                value.append(java.util.Arrays.hashCode(bytes));
            else if (field instanceof Collection<?> children)
                value.append(children.size());
            else if (field instanceof Map<?, ?> map)
                value.append(map);
            else if (!(p.getPropertyType(property) instanceof EntityType))
                value.append(field);
        }
        return value.toString();
    }

    @Override
    public void deactivateUser(String userId, String actorId) {
        var metadata = mappings();
        var p = metadata.get("SystemUser");
        Object user = find(p, userId, true);
        p.setPropertyValue(user, "isActive", "N");
        ((org.openelisglobal.systemuser.valueholder.SystemUser) user).setSysUserId(actorId);
        for (Object row : matching(metadata.get("LoginUser"), "loginName",
                List.of(((org.openelisglobal.systemuser.valueholder.SystemUser) user).getLoginName()))) {
            var login = (org.openelisglobal.login.valueholder.LoginUser) row;
            login.setAccountDisabled("Y");
            login.setSysUserId(actorId);
        }
        entityManager.flush();
    }

    @Override
    public void deleteUnusedUser(String userId, String actorId) {
        var metadata = mappings();
        Object unitRoles = find(metadata.get("UserLabUnitRoles"), userId, true);
        if (unitRoles != null) {
            entityManager.remove(unitRoles);
            entityManager.flush();
        }
        var roleQuery = entityManager.createQuery("from UserRole r where r.compoundId.systemUserId=:id",
                org.openelisglobal.userrole.valueholder.UserRole.class);
        NumericStringIdQuery.bind(roleQuery, "id", userId).getResultList().forEach(entityManager::remove);
        entityManager.flush();
        String loginName = ((org.openelisglobal.systemuser.valueholder.SystemUser) find(metadata.get("SystemUser"),
                userId, true)).getLoginName();
        for (Object login : matching(metadata.get("LoginUser"), "loginName", List.of(loginName)))
            entityManager.remove(login);
        entityManager.flush();
        for (String name : List.of("SystemUserModule", "SystemUserSection")) {
            var p = metadata.get(name);
            if (p == null)
                continue;
            Set<Object> refs = new HashSet<>();
            for (String property : p.getPropertyNames())
                if ("SystemUser".equals(target(p, property)) || property.equals("systemUserId"))
                    refs.addAll(matching(p, property, List.of(userId)));
            for (Object ref : refs)
                entityManager.remove(ref);
            entityManager.flush();
        }
        entityManager.remove(find(metadata.get("SystemUser"), userId, true));
        entityManager.flush();
    }

    @Override
    public void purgePatient(String patientId, DeletionScope scope, RecordDeletionRequest request) {
        var metadata = mappings();
        // Preserve issued prefixes as anonymous retired codes; never rewind counters.
        var prefixes = entityManager
                .createQuery("from PatientCugPrefix p where p.patientId=:id",
                        org.openelisglobal.sample.valueholder.PatientCugPrefix.class)
                .setParameter("id", Integer.valueOf(patientId)).getResultList();
        Set<Long> retiredPrefixes = new TreeSet<>();
        prefixes.forEach(prefix -> retiredPrefixes.add(prefix.getPrefix()));
        for (String id : scope.ids.getOrDefault("SampleItem", List.of())) {
            Object item = find(metadata.get("SampleItem"), id, false);
            Object code = metadata.get("SampleItem").getPropertyValue(item, "cugCode");
            if (code != null && code.toString().trim().matches("[0-9]+\\.[0-9]+"))
                retiredPrefixes.add(Long.parseLong(code.toString().trim().split("\\.")[0]));
        }
        for (Long prefix : retiredPrefixes) {
            var assigned = entityManager.find(org.openelisglobal.sample.valueholder.SampleCugPrefix.class,
                    prefix.toString());
            if (assigned == null) {
                assigned = new org.openelisglobal.sample.valueholder.SampleCugPrefix();
                assigned.setId(prefix.toString());
                assigned.setPrefix(prefix);
                assigned.setSysUserId(request.getRequestedBy());
                entityManager.persist(assigned);
            }
            RetiredPatientCode retired = new RetiredPatientCode();
            retired.setId(UUID.randomUUID().toString());
            retired.setPrefix(prefix);
            retired.setOperationId(request.getId());
            entityManager.persist(retired);
        }
        entityManager.flush();
        // The database admits only the independently approved manifest.
        enableSuppression(request.getId());
        try (var deletion = ScopedClinicalDeletion.open(scope)) {
            // Shared notebooks retain their contents and other patients' samples.
            // Only the link to the removed specimen is detached.
            if (scope.ids.containsKey("SampleItem")) {
                var notebookQuery = entityManager.createQuery(
                        "select distinct n from NoteBook n join n.samples i where i.id in (:ids)",
                        org.openelisglobal.notebook.valueholder.NoteBook.class);
                var books = NumericStringIdQuery.bindMany(notebookQuery, "ids", scope.ids.get("SampleItem"))
                        .getResultList();
                for (var book : books)
                    book.getSamples().removeIf(item -> scope.ids.get("SampleItem").contains(item.getId()));
                entityManager.flush();
            }
            if (scope.ids.containsKey("AnalysisNotificationConfig")) {
                for (Object row : loadSelected(metadata.get("AnalysisNotificationConfig"), scope))
                    ((org.openelisglobal.notification.valueholder.AnalysisNotificationConfig) row).getOptions().clear();
                entityManager.flush();
            }
            for (String field : List.of("parentResult", "parentAnalysis", "amendsAnalysisId", "repeatOfAnalysisId"))
                mutateSelected("Analysis", scope, "update Analysis e set e." + field + "=null where ");
            mutateSelected("Result", scope, "update Result e set e.parentResult=null where ");
            mutateSelected("SampleItem", scope, "update SampleItem e set e.parentSampleItem=null where ");
            Set<String> remaining = new TreeSet<>(scope.ids.keySet());
            remaining.remove("Person");
            remaining.remove("PersonAddress");
            while (!remaining.isEmpty()) {
                String leaf = remaining.stream()
                        .filter(parent -> remaining.stream()
                                .noneMatch(child -> !child.equals(parent) && depends(metadata.get(child), parent)))
                        .findFirst().orElseThrow(() -> new IllegalStateException("record.lifecycle.dependencyCycle"));
                for (Object row : loadSelected(metadata.get(leaf), scope))
                    if (entityManager.contains(row))
                        entityManager.remove(row);
                entityManager.flush();
                remaining.remove(leaf);
            }
            if (scope.ids.containsKey("Person")) {
                var q = entityManager.createQuery("from PersonAddress a where a.compoundId.targetId in (:ids)",
                        org.openelisglobal.address.valueholder.PersonAddress.class);
                NumericStringIdQuery.bindMany(q, "ids", scope.ids.get("Person")).getResultList()
                        .forEach(entityManager::remove);
                entityManager.flush();
                for (Object person : loadSelected(metadata.get("Person"), scope))
                    entityManager.remove(person);
            }
            entityManager.flush();
        }
        // Audit snapshots are removed by exact ownership; the operation receipt
        // remains.
        for (var entry : scope.ids.entrySet()) {
            mutate("delete from AuditEvent e where e.entityName=:entity and e.entityId in (:ids)",
                    Map.of("entity", entry.getKey(), "ids", entry.getValue()));
        }
        mutate("delete from AuditEvent e where e.patientId=:id", Map.of("id", patientId));
        for (var context : Map
                .of("Person", "personId", "Sample", "sampleId", "SampleItem", "sampleItemId", "Analysis", "analysisId")
                .entrySet())
            if (scope.ids.containsKey(context.getKey()))
                mutate("delete from AuditEvent e where e." + context.getValue() + " in (:ids)",
                        Map.of("ids", scope.ids.get(context.getKey())));
        entityManager.clear();
        // Bulk HQL bypasses ORM deletion events: explicitly remove the search document.
        if (!"false".equals(String
                .valueOf(entityManager.getEntityManagerFactory().getProperties().get("hibernate.search.enabled"))))
            org.hibernate.search.mapper.orm.Search.session(entityManager).indexingPlan()
                    .purge(org.openelisglobal.patient.valueholder.Patient.class, patientId, null);
    }

    private List<?> loadSelected(AbstractEntityPersister p, DeletionScope scope) {
        String entity = p.getMappedClass().getSimpleName();
        var ids = scope.ids.getOrDefault(entity, List.of());
        if (ids.isEmpty())
            return List.of();
        if (entity.equals("SampleAdditionalField")) {
            var q = entityManager.createQuery("from SampleAdditionalField f where f.sample.id in (:ids)");
            q.unwrap(org.hibernate.query.Query.class).setParameterList("ids", scope.ids.get("Sample"),
                    mappings().get("Sample").getIdentifierType());
            return q.getResultList();
        }
        var q = entityManager.createQuery(
                "from " + p.getEntityName() + " e where e." + p.getIdentifierPropertyName() + " in (:ids)");
        q.unwrap(org.hibernate.query.Query.class).setParameterList("ids",
                ids.stream().map(id -> convert(p.getIdentifierType(), id)).toList(), p.getIdentifierType());
        return q.getResultList();
    }

    private boolean depends(AbstractEntityPersister child, String parent) {
        if (child == null)
            return false;
        for (String property : OWNED_PROPERTIES.getOrDefault(child.getMappedClass().getSimpleName(), Set.of())) {
            Type type = child.getPropertyType(property);
            if (type instanceof org.hibernate.type.CollectionType collection) {
                var factory = entityManager.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class);
                if (parent.equals(simple(collection.getAssociatedEntityName(factory))))
                    return true;
            } else if (parent.equals(target(child, property)))
                return true;
        }
        for (String property : child.getPropertyNames()) {
            if (Set.of("parentResult", "parentAnalysis", "parentSampleItem").contains(property))
                continue;
            if (parent.equals(target(child, property)))
                return true;
        }
        return false;
    }

    private void mutateSelected(String entity, DeletionScope scope, String statement) {
        var ids = scope.ids.get(entity);
        if (ids == null || ids.isEmpty())
            return;
        var p = mappings().get(entity);
        mutate(statement + "e." + p.getIdentifierPropertyName() + " in (:ids)", Map.of("ids", ids));
    }

    private void enableSuppression(String id) {
        var call = entityManager.createStoredProcedureQuery("clinlims.begin_patient_suppression");
        call.registerStoredProcedureParameter(1, String.class, ParameterMode.IN);
        call.setParameter(1, id);
        var procedure = call.unwrap(org.hibernate.procedure.ProcedureCall.class);
        var outputs = procedure.getOutputs();
        try {
            outputs.getCurrent();
        } finally {
            outputs.release();
        }
    }

    @Override
    public boolean wasDeletedLogin(String login) {
        return !entityManager.createQuery(
                "select r.id from RecordDeletionRequest r where r.targetType='user' and r.fingerprint=:login and r.status='COMPLETED'",
                String.class).setParameter("login", "login:" + login).setMaxResults(1).getResultList().isEmpty();
    }

    @Override
    public void saveRequest(RecordDeletionRequest request) {
        var managed = entityManager.merge(request);
        entityManager.flush();
        request.setLastupdated(managed.getLastupdated());
    }

    @Override
    public RecordDeletionRequest getRequest(String id, boolean lock) {
        return lock ? entityManager.find(RecordDeletionRequest.class, id, LockModeType.PESSIMISTIC_WRITE)
                : entityManager.find(RecordDeletionRequest.class, id);
    }

    @Override
    public List<RecordDeletionRequest> externalFollowUpRecords() {
        return entityManager
                .createQuery("from RecordDeletionRequest r where r.status='EXTERNAL_PENDING' order by r.createdAt desc",
                        RecordDeletionRequest.class)
                .setMaxResults(100).getResultList();
    }

    private void mutate(String hql, Map<String, ?> parameters) {
        // Explicit bulk AST translation also supports installations using classic
        // SELECT HQL.
        var session = entityManager.unwrap(org.hibernate.engine.spi.SessionImplementor.class);
        Map<String, Object> expanded = new LinkedHashMap<>();
        for (var entry : parameters.entrySet()) {
            if (entry.getValue() instanceof Collection<?> values) {
                List<String> names = new ArrayList<>();
                int i = 0;
                for (Object value : values) {
                    String name = entry.getKey() + "_" + i++;
                    names.add(":" + name);
                    expanded.put(name, value);
                }
                hql = hql.replaceAll(":" + entry.getKey() + "\\b", String.join(",", names));
            } else
                expanded.put(entry.getKey(), entry.getValue());
        }
        var translator = new org.hibernate.hql.internal.ast.ASTQueryTranslatorFactory().createQueryTranslator(hql, hql,
                Map.of(), session.getFactory(), null);
        translator.compile(Map.of(), false);
        Map<String, org.hibernate.engine.spi.TypedValue> bindings = new LinkedHashMap<>();
        expanded.forEach((name, value) -> {
            Type type = translator.getParameterTranslations().getNamedParameterInformation(name).getExpectedType();
            bindings.put(name, new org.hibernate.engine.spi.TypedValue(type, convert(type, value.toString())));
        });
        var args = new org.hibernate.engine.spi.QueryParameters();
        args.setNamedParameters(bindings);
        args.setPositionalParameterTypes(new Type[0]);
        args.setPositionalParameterValues(new Object[0]);
        translator.executeUpdate(args, session);
    }
}
