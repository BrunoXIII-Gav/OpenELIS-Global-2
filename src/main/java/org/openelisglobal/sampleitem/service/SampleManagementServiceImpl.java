/**
 * The contents of this file are subject to the Mozilla Public License Version 1.1 (the "License");
 * you may not use this file except in compliance with the License. You may obtain a copy of the
 * License at http://www.mozilla.org/MPL/
 *
 * <p>Software distributed under the License is distributed on an "AS IS" basis, WITHOUT WARRANTY OF
 * ANY KIND, either express or implied. See the License for the specific language governing rights
 * and limitations under the License.
 *
 * <p>The Original Code is OpenELIS code.
 *
 * <p>Copyright (C) The Minnesota Department of Health. All Rights Reserved.
 */
package org.openelisglobal.sampleitem.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.validator.GenericValidator;
import org.openelisglobal.analysis.service.AnalysisService;
import org.openelisglobal.analysis.valueholder.Analysis;
import org.openelisglobal.common.services.IStatusService;
import org.openelisglobal.common.services.SampleOrderService;
import org.openelisglobal.common.services.StatusService;
import org.openelisglobal.common.services.StatusService.SampleStatus;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowPolicy;
import org.openelisglobal.orderadditionalfield.service.AlternateOrderFlowService;
import org.openelisglobal.patient.valueholder.Patient;
import org.openelisglobal.sample.bean.SampleTypeAdditionalFieldPayload;
import org.openelisglobal.sample.service.SampleAdditionalFieldRules;
import org.openelisglobal.sample.service.SampleCugService;
import org.openelisglobal.sample.service.SampleService;
import org.openelisglobal.sample.service.SampleTypeAdditionalFieldService;
import org.openelisglobal.sample.valueholder.Sample;
import org.openelisglobal.samplehuman.service.SampleHumanService;
import org.openelisglobal.sampleitem.dao.SampleItemDAO;
import org.openelisglobal.sampleitem.dto.AddTestsResponse;
import org.openelisglobal.sampleitem.dto.AliquotSummaryDTO;
import org.openelisglobal.sampleitem.dto.CancelTestResponse;
import org.openelisglobal.sampleitem.dto.CreateAliquotResponse;
import org.openelisglobal.sampleitem.dto.SampleItemDTO;
import org.openelisglobal.sampleitem.dto.SaveSampleManagementChangesResponse;
import org.openelisglobal.sampleitem.dto.SearchSamplesResponse;
import org.openelisglobal.sampleitem.dto.TestSummaryDTO;
import org.openelisglobal.sampleitem.form.AddTestsForm;
import org.openelisglobal.sampleitem.form.CancelTestForm;
import org.openelisglobal.sampleitem.form.CreateAliquotForm;
import org.openelisglobal.sampleitem.form.SaveSampleManagementChangesForm;
import org.openelisglobal.sampleitem.valueholder.SampleDataCompletionStatus;
import org.openelisglobal.sampleitem.valueholder.SampleItem;
import org.openelisglobal.test.service.TestService;
import org.openelisglobal.test.valueholder.Test;
import org.openelisglobal.typeofsample.service.TypeOfSampleTestService;
import org.openelisglobal.unitofmeasure.service.UnitOfMeasureService;
import org.openelisglobal.unitofmeasure.valueholder.UnitOfMeasure;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of SampleManagementService.
 *
 * <p>
 * Provides business logic for sample management operations including search,
 * aliquoting, and test management. All public methods execute within
 * transactions per Constitution III.6 (@Transactional in services only).
 *
 * <p>
 * Data Transfer Objects are compiled WITHIN transaction boundaries to prevent
 * LazyInitializationException per Constitution III.7.
 *
 * <p>
 * Related: Feature 001-sample-management
 */
@Service
public class SampleManagementServiceImpl implements SampleManagementService {

    private static final Pattern CUG_PATTERN = Pattern.compile("^[1-9][0-9]*\\.[1-9][0-9]*$");

    @Autowired
    private org.openelisglobal.sample.service.OrderTestRemovalService orderTestRemovalService;
    @Autowired
    private org.openelisglobal.sample.service.OrderAuthorizationService orderCancellationAuthorization;

    private void requireCancellationPermission(String actor, java.util.List<Analysis> analyses) {
        var tests = analyses.stream().map(Analysis::getTest).filter(java.util.Objects::nonNull).map(Test::getId)
                .filter(java.util.Objects::nonNull).toList();
        if (!orderCancellationAuthorization.canAccessAllTests(actor, tests, "cancel"))
            throw new AccessDeniedException("record.lifecycle.forbidden");
    }

    @Autowired
    private SampleHumanService sampleHumanService;

    @Autowired
    private SampleCugService sampleCugService;

    @Autowired
    private org.openelisglobal.sample.dao.SampleCugReservationDAO cugReservations;

    @Autowired
    private IStatusService visibilityStatuses;

    @Autowired
    private SampleService sampleService;

    @Autowired
    private SampleItemDAO sampleItemDAO;

    @Autowired
    private SampleItemService sampleItemService;

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private org.openelisglobal.authorization.service.ModuleAuthorizationService moduleAuthorizationService;

    @Autowired
    private org.openelisglobal.common.service.UserFieldOptionResolver userFieldOptionResolver;

    @Autowired
    private TestService testService;

    @Autowired
    private TypeOfSampleTestService typeOfSampleTestService;

    @Autowired
    private UnitOfMeasureService unitOfMeasureService;

    @Autowired
    private SampleTypeAdditionalFieldService sampleTypeAdditionalFieldService;

    @Autowired
    private ObjectProvider<SampleOrderService> sampleOrderServiceProvider;

    @Autowired
    private SampleManagementAuthorizationService sampleManagementAuthorizationService;

    @Autowired
    private AlternateOrderFlowService alternateOrderFlowService;

    @Override
    @Transactional(readOnly = true)
    public SearchSamplesResponse searchByAccessionNumber(String accessionNumber, boolean includeTests) {
        return searchByAccessionNumber(accessionNumber, includeTests, Collections.emptySet());
    }

    @Override
    @Transactional(readOnly = true)
    public SearchSamplesResponse searchByAccessionNumber(String accessionNumber, boolean includeTests,
            Set<String> restrictedFieldGroupKeys) {
        return searchByAccessionNumber(accessionNumber, includeTests, restrictedFieldGroupKeys, Collections.emptySet());
    }

    @Override
    @Transactional(readOnly = true)
    public SearchSamplesResponse searchByAccessionNumber(String accessionNumber, boolean includeTests,
            Set<String> restrictedFieldGroupKeys, Set<String> restrictedFieldTagKeys) {
        return searchByAccessionNumber(accessionNumber, includeTests, restrictedFieldGroupKeys, restrictedFieldTagKeys,
                SampleManagementAccess.fullAccess());
    }

    @Override
    @Transactional(readOnly = true)
    public SearchSamplesResponse searchByAccessionNumber(String accessionNumber, boolean includeTests,
            Set<String> restrictedFieldGroupKeys, Set<String> restrictedFieldTagKeys, SampleManagementAccess access) {
        if (access == null || !access.hasAnyAccess()) {
            return new SearchSamplesResponse(accessionNumber, new ArrayList<>(), 0);
        }
        String searchValue = accessionNumber == null ? null : accessionNumber.trim();
        // Step 1: Find sample by accession number (or CUG via SampleService fallback)
        Sample sample = sampleService.getSampleByAccessionNumber(searchValue);

        // Step 2: If no sample found, return empty results
        if (sample == null) {
            return new SearchSamplesResponse(accessionNumber, new ArrayList<>(), 0);
        }

        // If the search term is a CUG, only return that single sample item.
        SampleItem searchedByCug = sampleItemDAO.findSampleItemByCugCode(searchValue);
        List<SampleItem> sampleItems;
        if (searchedByCug != null && searchedByCug.getSample() != null
                && sample.getId().equals(searchedByCug.getSample().getId())) {
            sampleItems = new ArrayList<>();
            sampleItems.add(searchedByCug);
        } else {
            sampleItems = sampleItemDAO.getSampleItemsBySampleId(sample.getId());
        }

        // Step 4: If hierarchy is needed, use getSampleItemsWithHierarchy for eager
        // loading
        if (!sampleItems.isEmpty()) {
            List<String> sampleItemIds = sampleItems.stream().map(SampleItem::getId).collect(Collectors.toList());
            sampleItems = sampleItemDAO.getSampleItemsWithHierarchy(sampleItemIds);
        }
        // Step 5: Convert entities to DTOs WITHIN transaction boundary
        List<SampleItemDTO> dtos = sampleItems.stream()
                .filter(item -> org.openelisglobal.recordlifecycle.service.ClinicalRecordVisibility.current(item,
                        visibilityStatuses))
                .filter(item -> access.canView(item.getDataCompletionState()))
                .map(item -> convertToDTO(item, includeTests, access)).collect(Collectors.toList());

        // Step 6: Compile reception details here so this module never needs the
        // legacy SampleEdit endpoint, which is protected by Order permissions.
        SampleOrderService sampleOrderService = sampleOrderServiceProvider.getObject();
        sampleOrderService.setSample(sample);

        // Step 7: Return response with results
        SearchSamplesResponse response = new SearchSamplesResponse(sample.getAccessionNumber(), dtos, dtos.size());
        response.setOrderReceptionDetails(sampleOrderService.getSampleOrderItem());
        response.setCanRead(access.canRead());
        response.setCanComplete(access.canComplete());
        response.setCanUpdate(access.canUpdate());
        applyFieldRestrictions(response, restrictedFieldGroupKeys, restrictedFieldTagKeys);
        return response;
    }

    private void applyFieldRestrictions(SearchSamplesResponse response, Set<String> restrictedFieldGroupKeys,
            Set<String> restrictedFieldTagKeys) {
        Set<String> restrictions = restrictedFieldGroupKeys == null ? Collections.emptySet()
                : new HashSet<>(restrictedFieldGroupKeys);
        Set<String> tagRestrictions = restrictedFieldTagKeys == null ? Collections.emptySet()
                : new HashSet<>(restrictedFieldTagKeys);
        response.setRestrictedFieldGroupKeys(new ArrayList<>(restrictions));
        response.setRestrictedFieldTagKeys(new ArrayList<>(tagRestrictions));
        if (restrictions.isEmpty() && tagRestrictions.isEmpty()) {
            return;
        }

        if (restrictions.contains("patient-identity") || restrictions.contains("patient-demographics")
                || restrictions.contains("reception") || tagRestrictions.contains("order-reception")) {
            response.setOrderReceptionDetails(null);
        }

        response.getSampleItems().forEach(sampleItem -> {
            if (restrictions.contains("collection")) {
                sampleItem.setCollectionDate(null);
                sampleItem.setCollector(null);
                sampleItem.setCollectorUserId(null);
                removeAdditionalFields(sampleItem, "COLLECTION");
            }
            if (tagRestrictions.contains("cug-code")) {
                sampleItem.setCugCode(null);
            }
            if (tagRestrictions.contains("quantity")) {
                sampleItem.setQuantity(null);
                sampleItem.setRemainingQuantity(null);
            }
            if (tagRestrictions.contains("unit-of-measure")) {
                sampleItem.setUnitOfMeasure(null);
                sampleItem.setUnitOfMeasureId(null);
            }
            if (tagRestrictions.contains("collector")) {
                sampleItem.setCollector(null);
                sampleItem.setCollectorUserId(null);
            }
            if (tagRestrictions.contains("collection-date")) {
                sampleItem.setCollectionDate(null);
            }
            if (restrictions.contains("clinical-data")) {
                removeAdditionalFieldsExceptSection(sampleItem, "COLLECTION");
            }
            if (restrictions.contains("tests-and-results") || tagRestrictions.contains("tests")) {
                sampleItem.setOrderedTests(new ArrayList<>());
            }
            removeAdditionalFieldsByTag(sampleItem, tagRestrictions);
        });
    }

    private void removeAdditionalFields(SampleItemDTO sampleItem, String displaySection) {
        removeAdditionalFieldsMatching(sampleItem,
                field -> displaySection.equalsIgnoreCase(String.valueOf(field.getDisplaySection())));
    }

    private void removeAdditionalFieldsExceptSection(SampleItemDTO sampleItem, String displaySection) {
        removeAdditionalFieldsMatching(sampleItem,
                field -> !displaySection.equalsIgnoreCase(String.valueOf(field.getDisplaySection())));
    }

    private void removeAdditionalFieldsMatching(SampleItemDTO sampleItem,
            java.util.function.Predicate<SampleTypeAdditionalFieldPayload> shouldRemove) {
        List<SampleTypeAdditionalFieldPayload> fields = sampleItem.getAdditionalFields();
        if (fields == null || fields.isEmpty()) {
            return;
        }
        Set<String> removedFieldKeys = fields.stream().filter(shouldRemove)
                .map(SampleTypeAdditionalFieldPayload::getFieldKey).filter(key -> key != null && !key.isBlank())
                .collect(Collectors.toSet());
        sampleItem.setAdditionalFields(fields.stream().filter(shouldRemove.negate()).collect(Collectors.toList()));
        if (!removedFieldKeys.isEmpty()) {
            Map<String, String> values = new HashMap<>(sampleItem.getAdditionalFieldValues());
            removedFieldKeys.forEach(values::remove);
            sampleItem.setAdditionalFieldValues(values);
        }
    }

    private void removeAdditionalFieldsByTag(SampleItemDTO sampleItem, Set<String> tagRestrictions) {
        if (tagRestrictions.isEmpty()) {
            return;
        }
        removeAdditionalFieldsMatching(sampleItem,
                field -> field.getId() != null && tagRestrictions.contains("additional-field-" + field.getId()));
    }

    @Override
    @Transactional
    public CreateAliquotResponse createAliquot(CreateAliquotForm form, String sysUserId) {
        // Step 1: Validate and load parent sample item
        SampleItem parent = sampleItemService.getData(form.getParentSampleItemId());
        if (parent == null) {
            throw new IllegalArgumentException("Parent sample item not found: " + form.getParentSampleItemId());
        }

        BigDecimal totalQuantityToTransfer = form.getQuantityToTransfer();
        int numberOfAliquots = form.getNumberOfAliquots();

        // Default to 1 if not specified or invalid
        if (numberOfAliquots < 1) {
            numberOfAliquots = 1;
        }

        // Step 2: Validate quantity to transfer is positive
        if (totalQuantityToTransfer.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Quantity to transfer must be greater than 0");
        }

        // Step 3: Calculate quantity per aliquot (divide equally)
        BigDecimal quantityPerAliquot = totalQuantityToTransfer.divide(BigDecimal.valueOf(numberOfAliquots), 6,
                java.math.RoundingMode.HALF_UP);

        // Validate minimum quantity per aliquot
        BigDecimal minQuantity = new BigDecimal("0.001");
        if (quantityPerAliquot.compareTo(minQuantity) < 0) {
            throw new IllegalArgumentException(String.format(
                    "Cannot create %d aliquots: quantity per aliquot (%s) would be less than minimum (0.001)",
                    numberOfAliquots, quantityPerAliquot));
        }

        // Step 4: Validate parent can aliquot the total requested quantity
        if (!parent.canAliquot(totalQuantityToTransfer)) {
            BigDecimal parentRemaining = parent.getEffectiveRemainingQuantity();
            if (parentRemaining == null || parentRemaining.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                        "Cannot aliquot: parent sample item has no remaining quantity (all volume dispensed)");
            } else {
                throw new IllegalArgumentException(
                        String.format("Cannot aliquot: requested total volume (%s) exceeds remaining volume (%s)",
                                totalQuantityToTransfer, parentRemaining));
            }
        }

        // Step 5: Calculate starting sequence number
        int nextSequence = parent.getChildAliquots() != null ? parent.getChildAliquots().size() + 1 : 1;

        // Step 6: Create all aliquots
        List<SampleItem> createdAliquots = new ArrayList<>();
        for (int i = 0; i < numberOfAliquots; i++) {
            // Generate aliquot external ID with .{n} suffix
            String aliquotExternalId = parent.getExternalId() + "." + (nextSequence + i);

            // Create new aliquot sample item
            SampleItem aliquot = new SampleItem();
            aliquot.setSample(parent.getSample());
            aliquot.setTypeOfSample(parent.getTypeOfSample());
            aliquot.setUnitOfMeasure(parent.getUnitOfMeasure());
            aliquot.setExternalId(aliquotExternalId);
            aliquot.setQuantity(quantityPerAliquot.doubleValue()); // Store as quantity
            aliquot.setRemainingQuantity(quantityPerAliquot); // Initially, remaining = transferred
            aliquot.setParentSampleItem(parent);
            aliquot.setCollectionDate(parent.getCollectionDate());
            aliquot.setStatusId(parent.getStatusId());
            aliquot.setSortOrder(parent.getSortOrder());
            aliquot.setSysUserId(sysUserId); // Set for audit trail

            createdAliquots.add(aliquot);
        }

        // Step 7: Decrement parent's remaining quantity by total amount
        parent.decrementRemainingQuantity(totalQuantityToTransfer);
        parent.setSysUserId(sysUserId); // Set for audit trail

        // Step 8: Save all entities (parent update + all aliquots insert)
        sampleItemService.update(parent);
        for (SampleItem aliquot : createdAliquots) {
            sampleItemService.save(aliquot);
        }

        // Step 9: Convert to DTOs WITHIN transaction boundary
        List<SampleItemDTO> aliquotDTOs = createdAliquots.stream().map(aliquot -> convertToDTO(aliquot, false))
                .collect(Collectors.toList());
        BigDecimal updatedParentRemaining = parent.getEffectiveRemainingQuantity();

        // Step 10: Return response
        String message;
        if (numberOfAliquots == 1) {
            message = String.format(
                    "Aliquot %s created successfully from parent %s. Parent remaining quantity updated to %s.",
                    aliquotDTOs.get(0).getExternalId(), parent.getExternalId(), updatedParentRemaining);
        } else {
            String aliquotIds = createdAliquots.stream().map(SampleItem::getExternalId)
                    .collect(Collectors.joining(", "));
            message = String.format(
                    "%d aliquots created successfully from parent %s (%s each): %s. Parent remaining quantity updated to %s.",
                    numberOfAliquots, parent.getExternalId(), quantityPerAliquot, aliquotIds, updatedParentRemaining);
        }

        return new CreateAliquotResponse(aliquotDTOs, updatedParentRemaining, quantityPerAliquot, message);
    }

    /**
     * Convert SampleItem entity to DTO with all relationships loaded.
     *
     * <p>
     * This method MUST be called within transaction boundaries to access
     * lazy-loaded associations (parent, children, tests).
     *
     * @param sampleItem   the entity to convert
     * @param includeTests whether to load ordered tests
     * @return populated DTO
     */
    private SampleItemDTO convertToDTO(SampleItem sampleItem, boolean includeTests) {
        SampleItemDTO dto = convertToDTO(sampleItem, includeTests, SampleManagementAccess.fullAccess());
        return dto;
    }

    private void applyWorkflow(SampleItemDTO dto, SampleItem sampleItem) {
        boolean alternate = isAlternateOrderFlow(sampleItem);
        boolean allowed = alternate && hasProcessingException(sampleItem);
        dto.setAlternateOrderFlow(alternate);
        dto.setAlternateOrderFlowProcessingAllowed(allowed);
        dto.setAlternateFlowTestAssociationAllowed(alternate && dto.isEditable()
                && (sampleItem.hasRemainingQuantity() || hasUnrecordedOriginalVolume(sampleItem)));
        dto.setEditable(dto.isEditable() && (!alternate || allowed));
    }

    private boolean hasUnrecordedOriginalVolume(SampleItem item) {
        return !item.isAliquot() && item.getQuantity() == null && item.getRemainingQuantity() == null;
    }

    private boolean hasProcessingException(SampleItem item) {
        List<Analysis> analyses = analysisService.getAnalysesBySampleItem(item);
        if (analyses == null)
            return false;
        String cancelled = StatusService.getInstance().getStatusID(StatusService.AnalysisStatus.Canceled);
        return analyses.stream().anyMatch(analysis -> !java.util.Objects.equals(cancelled, analysis.getStatusId())
                && AlternateOrderFlowPolicy.isResultsOnly(true, analysis.getTest()));
    }

    private void requireTestProcessingAllowed(SampleItem item, Test test) {
        if (!AlternateOrderFlowPolicy.allowsProcessing(isAlternateOrderFlow(item), test)) {
            throw new IllegalStateException("sample.management.alternateOrderFlow.processingBlocked");
        }
    }

    private boolean isAlternateOrderFlow(SampleItem sampleItem) {
        return sampleItem.getSample() != null && sampleItem.getSample().getId() != null
                && alternateOrderFlowService.isAlternateOrderFlow(sampleItem.getSample().getId());
    }

    private void requireNormalOrderFlow(SampleItem sampleItem) {
        if (isAlternateOrderFlow(sampleItem) && !hasProcessingException(sampleItem)) {
            throw new IllegalStateException("sample.management.alternateOrderFlow.processingBlocked");
        }
    }

    private SampleItemDTO convertToDTO(SampleItem sampleItem, boolean includeTests, SampleManagementAccess access) {
        SampleItemDTO dto = new SampleItemDTO();

        // Basic fields
        dto.setId(sampleItem.getId());
        dto.setExternalId(sampleItem.getExternalId());
        dto.setCugCode(sampleItem.getCugCode());
        if (GenericValidator.isBlankOrNull(sampleItem.getCugCode())) {
            dto.setCugPrefix(getPatientCugPrefix(sampleItem));
        }
        dto.setSampleAccessionNumber(
                sampleItem.getSample() != null ? sampleItem.getSample().getAccessionNumber() : null);

        // Sample type
        if (sampleItem.getTypeOfSample() != null) {
            dto.setSampleType(sampleItem.getTypeOfSample().getDescription());
            dto.setSampleTypeId(sampleItem.getTypeOfSample().getId());
        }

        // Quantity fields (use quantity column as original, remainingQuantity for
        // aliquoting)
        dto.setQuantity(sampleItem.getQuantity());
        dto.setRemainingQuantity(sampleItem.getRemainingQuantity());

        // Unit of measure
        if (sampleItem.getUnitOfMeasure() != null) {
            dto.setUnitOfMeasure(sampleItem.getUnitOfMeasure().getUnitOfMeasureName());
            dto.setUnitOfMeasureId(sampleItem.getUnitOfMeasure().getId());
        }

        // Status
        if (sampleItem.getStatusId() != null) {
            dto.setStatusId(sampleItem.getStatusId());
            // Status description would come from status service if needed
        }
        dto.setDataCompletionStatus(sampleItem.getDataCompletionState().name());
        dto.setEditable(access.canEdit(sampleItem.getDataCompletionState()));

        // Collection date
        dto.setCollectionDate(sampleItem.getCollectionDate());
        dto.setCollector(sampleItem.getCollector());
        dto.setCollectorUserId(sampleItem.getCollectorUserId());

        if (sampleItem.getTypeOfSample() != null) {
            dto.setAdditionalFields(sampleTypeAdditionalFieldService
                    .getFieldsForSampleType(sampleItem.getTypeOfSample().getId(), false, true));
            dto.getAdditionalFields().stream()
                    .filter(field -> userFieldOptionResolver.isUserFieldType(field.getFieldType())).forEach(field -> {
                        List<org.openelisglobal.common.service.UserFieldOptionResolver.ResolvedUserOption> candidates = userFieldOptionResolver
                                .filterForFieldAccess(
                                        userFieldOptionResolver.resolveSampleUserOptions(field.getMetadataJson(),
                                                "sample-management", sampleItem.getId()),
                                        field.getMetadataJson(), "sample-management",
                                        "COLLECTION".equals(field.getDisplaySection()) ? "collection" : "reception",
                                        "additional-field-" + field.getId());
                        field.setOptions(candidates.stream().map(candidate -> {
                            org.openelisglobal.sample.bean.SampleTypeAdditionalFieldOptionPayload option = new org.openelisglobal.sample.bean.SampleTypeAdditionalFieldOptionPayload();
                            option.setOptionKey(candidate.optionKey());
                            option.setOptionLabel(candidate.label());
                            option.setActive(true);
                            return option;
                        }).toList());
                    });
            dto.setAdditionalFieldValues(sampleTypeAdditionalFieldService
                    .getFieldValuesForSampleItem(sampleItem.getTypeOfSample().getId(), sampleItem.getId()));
        }

        // Parent-child relationships (eagerly loaded via getSampleItemsWithHierarchy)
        if (sampleItem.getParentSampleItem() != null) {
            dto.setParentId(sampleItem.getParentSampleItem().getId());
            dto.setParentExternalId(sampleItem.getParentSampleItem().getExternalId());
        }

        // Child aliquots
        if (sampleItem.getChildAliquots() != null && !sampleItem.getChildAliquots().isEmpty()) {
            List<AliquotSummaryDTO> childDtos = sampleItem.getChildAliquots().stream()
                    .filter(child -> org.openelisglobal.recordlifecycle.service.ClinicalRecordVisibility.current(child,
                            visibilityStatuses))
                    .map(this::convertToAliquotSummary).collect(Collectors.toList());
            dto.setChildAliquots(childDtos);
        }

        // Computed fields
        dto.setHasRemainingQuantity(sampleItem.hasRemainingQuantity());
        dto.setAliquot(sampleItem.isAliquot());
        dto.setNestingLevel(sampleItem.getNestingLevel());

        // Ordered tests (if requested) - exclude cancelled tests
        if (includeTests) {
            List<Analysis> analyses = analysisService.getAnalysesBySampleItem(sampleItem);
            if (analyses != null && !analyses.isEmpty()) {
                // Filter out cancelled tests
                IStatusService statusService = StatusService.getInstance();
                String cancelledStatusId = statusService.getStatusID(StatusService.AnalysisStatus.Canceled);

                List<TestSummaryDTO> testDtos = analyses.stream()
                        .filter(a -> !cancelledStatusId.equals(a.getStatusId())).map(this::convertToTestSummary)
                        .collect(Collectors.toList());
                dto.setOrderedTests(testDtos);
            }
        }

        // Metadata
        dto.setLastupdated(sampleItem.getLastupdated());
        applyWorkflow(dto, sampleItem);

        return dto;
    }

    /**
     * Convert SampleItem to lightweight AliquotSummaryDTO.
     *
     * @param sampleItem the aliquot entity
     * @return summary DTO
     */
    private AliquotSummaryDTO convertToAliquotSummary(SampleItem sampleItem) {
        AliquotSummaryDTO dto = new AliquotSummaryDTO();
        dto.setId(sampleItem.getId());
        dto.setExternalId(sampleItem.getExternalId());
        dto.setQuantity(sampleItem.getQuantity());
        dto.setRemainingQuantity(sampleItem.getRemainingQuantity());
        dto.setCreatedDate(sampleItem.getLastupdated());
        return dto;
    }

    /**
     * Convert Analysis entity to TestSummaryDTO.
     *
     * @param analysis the analysis entity
     * @return test summary DTO
     */
    private TestSummaryDTO convertToTestSummary(Analysis analysis) {
        TestSummaryDTO dto = new TestSummaryDTO();
        dto.setAnalysisId(analysis.getId());

        if (analysis.getTest() != null) {
            dto.setTestId(analysis.getTest().getId());
            dto.setAlternateOrderFlowProcessingAllowed(
                    AlternateOrderFlowPolicy.isResultsOnly(true, analysis.getTest()));
            // Use getName() or getDescription() for test name
            String testName = analysis.getTest().getName() != null ? analysis.getTest().getName()
                    : analysis.getTest().getDescription();
            dto.setTestName(testName);
        }

        if (analysis.getStatusId() != null) {
            dto.setStatus(analysis.getStatusId());
        }

        // StartedDate is java.sql.Date, but TestSummaryDTO expects Timestamp
        // Convert Date to Timestamp
        if (analysis.getStartedDate() != null) {
            dto.setOrderedDate(new java.sql.Timestamp(analysis.getStartedDate().getTime()));
        }

        return dto;
    }

    @Override
    @Transactional
    public AddTestsResponse addTestsToSamples(AddTestsForm form, String sysUserId) {
        List<AddTestsResponse.TestAdditionResult> results = new ArrayList<>();
        int successCount = 0;

        // Step 1: Validate and cache tests
        List<Test> tests = new ArrayList<>();
        for (String testId : form.getTestIds()) {
            Test test = testService.getTestById(testId);
            if (test == null) {
                throw new IllegalArgumentException("Test not found: " + testId);
            }
            tests.add(test);
        }

        // Step 2: Validate and process each sample item
        for (String sampleItemId : form.getSampleItemIds()) {
            SampleItem sampleItem = sampleItemService.getData(sampleItemId);
            if (sampleItem == null) {
                throw new IllegalArgumentException("Sample item not found: " + sampleItemId);
            }

            // Original alternate-flow specimens may need a test association before their
            // first volume can be recorded. Recorded, exhausted volume remains blocked.
            for (Test test : tests)
                requireTestProcessingAllowed(sampleItem, test);
            boolean alternate = isAlternateOrderFlow(sampleItem);
            if (alternate) {
                if (!sampleManagementAuthorizationService.getAccess(sysUserId)
                        .canEdit(sampleItem.getDataCompletionState())) {
                    throw new AccessDeniedException("sample.management.addTests.error.notEditable");
                }
                Set<String> compatibleTestIds = typeOfSampleTestService
                        .getTypeOfSampleTestsForSampleType(sampleItem.getTypeOfSampleId()).stream()
                        .map(link -> link.getTestId()).collect(Collectors.toSet());
                for (Test test : tests) {
                    if (!test.isActive() || !Boolean.TRUE.equals(test.getOrderable())
                            || !compatibleTestIds.contains(test.getId())) {
                        throw new IllegalArgumentException("sample.management.addTests.error.incompatibleTest");
                    }
                }
            }
            if (!sampleItem.hasRemainingQuantity() && !(alternate && hasUnrecordedOriginalVolume(sampleItem))) {
                throw new IllegalStateException(
                        String.format("Cannot add tests to sample item %s: all volume has been dispensed",
                                sampleItem.getExternalId() != null ? sampleItem.getExternalId() : sampleItemId));
            }

            // Process each test for this sample item
            AddTestsResponse.TestAdditionResult result = new AddTestsResponse.TestAdditionResult();
            result.setSampleItemId(sampleItemId);
            result.setSampleItemExternalId(sampleItem.getExternalId());
            result.setSuccess(true);

            List<String> addedTestIds = new ArrayList<>();
            List<String> skippedTestIds = new ArrayList<>();

            for (Test test : tests) {
                // Check for duplicate (test already ordered for this sample item)
                Analysis existingAnalysis = analysisService.getAnalysisBySampleItemAndTest(sampleItemId, test.getId());

                if (existingAnalysis != null) {
                    // Skip duplicate
                    skippedTestIds.add(test.getId());
                } else {
                    // Create new Analysis
                    Analysis analysis = analysisService.buildAnalysis(test, sampleItem);
                    analysis.setSysUserId(sysUserId);

                    // Save the analysis
                    analysisService.insert(analysis);
                    addedTestIds.add(test.getId());
                    successCount++;
                }
            }

            result.setAddedTestIds(addedTestIds);
            result.setSkippedTestIds(skippedTestIds);

            // Set message based on results
            if (addedTestIds.isEmpty() && !skippedTestIds.isEmpty()) {
                result.setMessage("All tests already ordered for this sample");
            } else if (!skippedTestIds.isEmpty()) {
                result.setMessage(String.format("%d test(s) added, %d test(s) skipped (already ordered)",
                        addedTestIds.size(), skippedTestIds.size()));
            } else {
                result.setMessage(String.format("%d test(s) added successfully", addedTestIds.size()));
            }

            results.add(result);
        }

        return new AddTestsResponse(successCount, results);
    }

    @Override
    @Transactional
    public CancelTestResponse cancelTest(CancelTestForm form, String sysUserId) {
        org.openelisglobal.recordlifecycle.service.CancellationReason.require(form.getReason());
        // Step 1: Load the analysis
        Analysis analysis = analysisService.getAnalysisById(form.getAnalysisId());
        if (analysis == null) {
            throw new IllegalArgumentException("Analysis not found: " + form.getAnalysisId());
        }

        // Step 2: Validate analysis belongs to the specified sample item
        if (analysis.getSampleItem() == null || !analysis.getSampleItem().getId().equals(form.getSampleItemId())) {
            throw new IllegalArgumentException("Analysis does not belong to specified sample item");
        }

        // Step 3: Check if analysis can be cancelled (not already completed/finalized)
        requireTestProcessingAllowed(analysis.getSampleItem(), analysis.getTest());
        IStatusService statusService = StatusService.getInstance();
        String currentStatusId = analysis.getStatusId();

        // Analysis can only be cancelled if status is NotStarted or TechnicalAcceptance
        boolean canCancel = statusService.matches(currentStatusId, StatusService.AnalysisStatus.NotStarted)
                || statusService.matches(currentStatusId, StatusService.AnalysisStatus.TechnicalAcceptance);

        if (!canCancel) {
            String statusName = statusService.getStatusNameFromId(currentStatusId);
            throw new IllegalStateException(String.format("Cannot cancel test: analysis is already %s",
                    statusName != null ? statusName : "in a non-cancellable state"));
        }

        requireCancellationPermission(sysUserId, java.util.List.of(analysis));
        orderTestRemovalService.validateRemoval(java.util.List.of(analysis));

        // Step 4: Get test name for response before updating
        String testName = analysis.getTest() != null
                ? (analysis.getTest().getName() != null ? analysis.getTest().getName()
                        : analysis.getTest().getDescription())
                : "Unknown Test";

        // Step 5: Set status to Canceled
        String canceledStatusId = statusService.getStatusID(StatusService.AnalysisStatus.Canceled);
        analysis.setCancellationReason(form.getReason());
        analysis.setStatusId(canceledStatusId);
        analysis.setSysUserId(sysUserId);

        // Step 6: Update the analysis
        analysisService.update(analysis);

        // Step 7: Return success response
        return new CancelTestResponse(analysis.getId(), testName, true,
                String.format("Test '%s' has been cancelled successfully", testName));
    }

    @Override
    @Transactional
    public SaveSampleManagementChangesResponse saveSampleManagementChanges(SaveSampleManagementChangesForm form,
            String sysUserId) {
        int updatedSamples = 0;
        int cancelledTests = 0;
        IStatusService statusService = StatusService.getInstance();
        String cancelledAnalysisStatus = statusService.getStatusID(StatusService.AnalysisStatus.Canceled);
        String cancelledSampleStatus = statusService.getStatusID(SampleStatus.Canceled);

        SampleManagementAccess access = sampleManagementAuthorizationService.getAccess(sysUserId);
        for (SaveSampleManagementChangesForm.SampleUpdate update : form.getSampleUpdates()) {
            SampleItem sampleItem = sampleItemService.getData(update.getSampleItemId());
            if (sampleItem == null) {
                throw new IllegalArgumentException("Sample item not found: " + update.getSampleItemId());
            }
            if (sampleItem.getSample() == null) {
                throw new IllegalArgumentException("Sample not found for sample item: " + update.getSampleItemId());
            }
            Patient patient = sampleHumanService.getPatientForSample(sampleItem.getSample());
            if (patient != null) {
                cugReservations.lockPatientForCug(patient.getId());
            }
            // The row may have been read before waiting for a patient prefix
            // change. Re-read it under a row lock before applying the payload.
            sampleItemDAO.lockAndRefreshForCugChange(sampleItem);
            if (!access.canEdit(sampleItem.getDataCompletionState())) {
                throw new AccessDeniedException("User cannot modify this sample in its current completion state");
            }

            requireNormalOrderFlow(sampleItem);
            if (isAlternateOrderFlow(sampleItem) && Boolean.TRUE.equals(update.getRemoveSample())) {
                throw new IllegalStateException("sample.management.alternateOrderFlow.processingBlocked");
            }
            applySampleItemCoreUpdates(sampleItem, update, sysUserId);
            sampleItem.setSysUserId(sysUserId);
            // Auditing detaches the input. Keep it detached for the next audit comparison,
            // but use the version returned by merge for subsequent updates in this
            // transaction.
            SampleItem persistedSampleItem = sampleItemService.update(sampleItem);
            sampleItem.setLastupdated(persistedSampleItem.getLastupdated());
            updatedSamples++;

            Map<String, String> additionalFieldValues = update.getAdditionalFieldValues();
            if (additionalFieldValues != null && !additionalFieldValues.isEmpty()) {
                sampleTypeAdditionalFieldService.validateAndPersistSampleItemValues(sampleItem.getTypeOfSampleId(),
                        sampleItem.getId(), additionalFieldValues, sysUserId, null, false);
            }

            if (Boolean.TRUE.equals(update.getRemoveSample())) {
                org.openelisglobal.recordlifecycle.service.CancellationReason.require(form.getCancellationReason());
                java.util.List<Analysis> removalAnalyses = analysisService.getAnalysesBySampleItem(sampleItem);
                requireCancellationPermission(sysUserId, removalAnalyses);
                orderTestRemovalService.validateRemoval(removalAnalyses);
                sampleItem.setCancellationReason(form.getCancellationReason());
                sampleItem.setStatusId(cancelledSampleStatus);
                sampleItem.setVoided(true);
                sampleItem.setSysUserId(sysUserId);
                sampleItemService.update(sampleItem);
                if (patient != null) {
                    sampleCugService.releaseRemovedSampleCug(sampleItem, patient.getId(), sysUserId);
                }

                List<Analysis> analyses = analysisService.getAnalysesBySampleItem(sampleItem);
                for (Analysis analysis : analyses) {
                    if (!cancelledAnalysisStatus.equals(analysis.getStatusId())) {
                        analysis.setCancellationReason(form.getCancellationReason());
                        analysis.setStatusId(cancelledAnalysisStatus);
                        analysis.setSysUserId(sysUserId);
                        analysisService.update(analysis);
                        cancelledTests++;
                    }
                }
            } else {
                SampleDataCompletionStatus completionState = hasCompletedSampleData(sampleItem)
                        ? SampleDataCompletionStatus.COMPLETED
                        : SampleDataCompletionStatus.PENDING_COMPLETION;
                if (sampleItem.getDataCompletionState() != completionState) {
                    sampleItem.setDataCompletionState(completionState);
                    sampleItem.setSysUserId(sysUserId);
                    sampleItemService.update(sampleItem);
                }
            }

            for (SaveSampleManagementChangesForm.CurrentTestUpdate testUpdate : update.getCurrentTests()) {
                if (!Boolean.TRUE.equals(testUpdate.getCanceled())) {
                    continue;
                }
                Analysis analysis = analysisService.getAnalysisById(testUpdate.getAnalysisId());
                if (analysis == null) {
                    continue;
                }
                if (analysis.getSampleItem() == null || !analysis.getSampleItem().getId().equals(sampleItem.getId())) {
                    continue;
                }
                requireTestProcessingAllowed(sampleItem, analysis.getTest());
                org.openelisglobal.recordlifecycle.service.CancellationReason.require(form.getCancellationReason());
                requireCancellationPermission(sysUserId, java.util.List.of(analysis));
                orderTestRemovalService.validateRemoval(java.util.List.of(analysis));
                analysis.setCancellationReason(form.getCancellationReason());
                if (!cancelledAnalysisStatus.equals(analysis.getStatusId())) {
                    analysis.setStatusId(cancelledAnalysisStatus);
                    analysis.setSysUserId(sysUserId);
                    analysisService.update(analysis);
                    cancelledTests++;
                }
            }
        }

        String message = String.format("Saved changes for %d sample(s). Cancelled %d test(s).", updatedSamples,
                cancelledTests);
        return new SaveSampleManagementChangesResponse(updatedSamples, cancelledTests, message);
    }

    private boolean hasCompletedSampleData(SampleItem sampleItem) {
        return sampleItem.getQuantity() != null && sampleItem.getUnitOfMeasure() != null
                && !GenericValidator.isBlankOrNull(sampleItem.getCollector()) && sampleItem.getCollectionDate() != null
                && hasCompletedRequiredAdditionalFields(sampleItem);
    }

    private boolean hasCompletedRequiredAdditionalFields(SampleItem sampleItem) {
        List<SampleTypeAdditionalFieldPayload> fields = sampleTypeAdditionalFieldService
                .getFieldsForSampleType(sampleItem.getTypeOfSampleId(), false, false);
        if (fields.isEmpty()) {
            return true;
        }

        Map<String, String> values = sampleTypeAdditionalFieldService
                .getFieldValuesForSampleItem(sampleItem.getTypeOfSampleId(), sampleItem.getId());
        return SampleAdditionalFieldRules.complete(fields, values);
    }

    private void applySampleItemCoreUpdates(SampleItem sampleItem, SaveSampleManagementChangesForm.SampleUpdate update,
            String actorId) {
        applyCugUpdate(sampleItem, update);

        BigDecimal previousQuantity = sampleItem.getQuantity() == null ? null
                : BigDecimal.valueOf(sampleItem.getQuantity());
        BigDecimal previousRemainingQuantity = sampleItem.getRemainingQuantity();
        BigDecimal nextQuantity = parseQuantityValue(update.getQuantity());

        sampleItem.setQuantity(nextQuantity == null ? null : nextQuantity.doubleValue());
        reconcileRemainingQuantityAfterQuantityEdit(sampleItem, previousQuantity, previousRemainingQuantity,
                nextQuantity);

        if (GenericValidator.isBlankOrNull(update.getUnitOfMeasureId())) {
            sampleItem.setUnitOfMeasure(null);
        } else {
            UnitOfMeasure unitOfMeasure = unitOfMeasureService.getUnitOfMeasureById(update.getUnitOfMeasureId());
            sampleItem.setUnitOfMeasure(unitOfMeasure);
        }

        if (!moduleAuthorizationService.getRestrictedFieldGroupKeys(actorId, "sample-management").contains("collection")
                && !moduleAuthorizationService.getRestrictedFieldTagKeys(actorId, "sample-management")
                        .contains("collector")) {
            String collectorId = org.apache.commons.lang3.StringUtils.trimToNull(update.getCollectorUserId());
            String previousId = sampleItem.getCollectorUserId();
            if (collectorId != null && !java.util.Objects.equals(collectorId, previousId)) {
                String label = userFieldOptionResolver.resolveCollectorOptions(sampleItem.getId()).stream()
                        .filter(option -> collectorId.equals(option.optionKey())).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Selected collector is not eligible for this sample"))
                        .label();
                sampleItem.setCollector(label);
                sampleItem.setCollectorUserId(collectorId);
            } else if (collectorId == null && org.apache.commons.lang3.StringUtils.isBlank(update.getCollector())) {
                sampleItem.setCollectorUserId(null);
                sampleItem.setCollector(null);
            } else if (collectorId == null
                    && !java.util.Objects.equals(update.getCollector(), sampleItem.getCollector())) {
                throw new IllegalArgumentException("A new collector assignment requires an eligible user ID");
            }

        }

        sampleItem.setCollectionDate(parseCollectionTimestamp(update.getCollectionDate(), update.getCollectionTime()));
    }

    private BigDecimal parseQuantityValue(String rawQuantity) {
        if (GenericValidator.isBlankOrNull(rawQuantity)) {
            return null;
        }

        try {
            return new BigDecimal(rawQuantity.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid quantity: " + rawQuantity);
        }
    }

    private void reconcileRemainingQuantityAfterQuantityEdit(SampleItem sampleItem, BigDecimal previousQuantity,
            BigDecimal previousRemainingQuantity, BigDecimal nextQuantity) {
        if (previousRemainingQuantity == null) {
            return;
        }

        if (nextQuantity == null) {
            sampleItem.setRemainingQuantity(null);
            return;
        }

        BigDecimal baselineQuantity = previousQuantity == null ? previousRemainingQuantity : previousQuantity;
        BigDecimal delta = nextQuantity.subtract(baselineQuantity);
        BigDecimal nextRemainingQuantity = previousRemainingQuantity.add(delta);

        if (nextRemainingQuantity.compareTo(BigDecimal.ZERO) < 0) {
            BigDecimal alreadyConsumed = baselineQuantity.subtract(previousRemainingQuantity);
            if (alreadyConsumed.compareTo(BigDecimal.ZERO) < 0) {
                alreadyConsumed = BigDecimal.ZERO;
            }
            throw new IllegalArgumentException(
                    String.format("Updated quantity (%s) cannot be less than the amount already used (%s).",
                            nextQuantity.stripTrailingZeros().toPlainString(),
                            alreadyConsumed.stripTrailingZeros().toPlainString()));
        }

        sampleItem.setRemainingQuantity(nextRemainingQuantity);
    }

    private void applyCugUpdate(SampleItem sampleItem, SaveSampleManagementChangesForm.SampleUpdate update) {
        String cugCode = GenericValidator.isBlankOrNull(update.getCugCode()) ? null : update.getCugCode().trim();
        if (GenericValidator.isBlankOrNull(cugCode)) {
            throw new IllegalArgumentException("sample.cug.required");
        }
        String currentCugCode = GenericValidator.isBlankOrNull(sampleItem.getCugCode()) ? null
                : sampleItem.getCugCode().trim();
        // Editing collection data must not silently renumber historical samples.
        if (cugCode.equals(currentCugCode)) {
            return;
        }
        String prefix = validatedCugPrefix(cugCode);
        if (currentCugCode != null && !prefix.equals(validatedCugPrefix(currentCugCode))) {
            throw new IllegalArgumentException("sample.cug.prefix.readonly");
        }
        String patientPrefix = getPatientCugPrefix(sampleItem);
        if (patientPrefix != null && !prefix.equals(patientPrefix)) {
            throw new IllegalArgumentException("sample.cug.patient.prefix.mismatch");
        }
        if (currentCugCode == null && patientPrefix == null) {
            throw new IllegalArgumentException("sample.cug.patient.required");
        }
        if (sampleItemDAO.existsByCugCode(cugCode)) {
            throw new IllegalArgumentException("sample.cug.sample.duplicate");
        }
        sampleItem.setCugCode(cugCode);
    }

    private String getPatientCugPrefix(SampleItem sampleItem) {
        Patient patient = sampleItem.getSample() == null ? null
                : sampleHumanService.getPatientForSample(sampleItem.getSample());
        return patient == null ? null : sampleCugService.getPatientPrefix(patient.getId());
    }

    private String validatedCugPrefix(String cugCode) {
        if (!CUG_PATTERN.matcher(cugCode).matches()) {
            throw new IllegalArgumentException("sample.cug.invalid.format");
        }
        int separator = cugCode.indexOf('.');
        try {
            if (Long.parseLong(cugCode.substring(0, separator)) == Long.MAX_VALUE) {
                throw new NumberFormatException();
            }
            Long.parseLong(cugCode.substring(separator + 1));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("sample.cug.invalid.format");
        }
        return cugCode.substring(0, separator);
    }

    private Timestamp parseCollectionTimestamp(String dateValue, String timeValue) {
        if (GenericValidator.isBlankOrNull(dateValue)) {
            return null;
        }

        try {
            LocalDate collectionDate = parseCollectionLocalDate(dateValue);
            LocalTime collectionTime = parseCollectionLocalTime(timeValue);
            return Timestamp.valueOf(LocalDateTime.of(collectionDate, collectionTime));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Invalid collection date/time format");
        }
    }

    private LocalDate parseCollectionLocalDate(String dateValue) {
        String trimmedDate = dateValue == null ? "" : dateValue.trim();
        if (trimmedDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(trimmedDate, DateTimeFormatter.ISO_LOCAL_DATE);
        }

        try {
            return LocalDate.parse(trimmedDate, DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        } catch (DateTimeParseException ignored) {
            return LocalDate.parse(trimmedDate, DateTimeFormatter.ofPattern("MM/dd/yyyy"));
        }
    }

    private LocalTime parseCollectionLocalTime(String timeValue) {
        if (GenericValidator.isBlankOrNull(timeValue)) {
            return LocalTime.of(0, 0);
        }

        String trimmed = timeValue.trim();
        String upper = trimmed.toUpperCase();
        if (upper.endsWith("AM") || upper.endsWith("PM")) {
            return LocalTime.parse(upper, DateTimeFormatter.ofPattern("h:mm a"));
        }

        try {
            return LocalTime.parse(trimmed, DateTimeFormatter.ofPattern("H:mm"));
        } catch (DateTimeParseException ignored) {
            return LocalTime.parse(trimmed, DateTimeFormatter.ofPattern("HH:mm:ss"));
        }
    }
}
