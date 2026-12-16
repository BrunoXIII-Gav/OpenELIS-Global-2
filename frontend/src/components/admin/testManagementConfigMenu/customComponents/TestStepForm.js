import UserFieldPermissionConfig, {
  userTaskFromMetadata,
} from "./UserFieldPermissionConfig.js";
import React, { useState, useEffect, useRef, useContext } from "react";
import {
  Heading,
  Button,
  Grid,
  Column,
  Section,
  Select,
  SelectItem,
  TextInput,
  Checkbox,
  Row,
  FlexGrid,
  Tag,
  NumberInput,
  RadioButtonGroup,
  RadioButton,
  ClickableTile,
  Loading,
  MultiSelect,
} from "@carbon/react";
import { NotificationKinds } from "../../../common/CustomNotification.js";
import { FormattedMessage, useIntl } from "react-intl";
import { Formik, Form } from "formik";
import * as Yup from "yup";
import { CustomCommonSortableOrderList } from "./../sortableListComponent/SortableList.js";
import { getFromOpenElisServer } from "../../../utils/Utils.js";
import { NotificationContext } from "../../../layout/Layout.js";
import { extractAgeRangeParts } from "./TestFormData.js";
import AdditionalFieldOptionsEditor from "./AdditionalFieldOptionsEditor.js";
import ResultFieldConditions from "./ResultFieldConditions";
import { rulesFromMetadata, rulesToMetadata } from "./FieldConditionsEditor";
import "./TestAdditionalFields.scss";
import { CustomTestDataDisplay } from "./CustomTestDataDisplay";
import { TestReviewSummary } from "./TestReviewSummary";
import {
  canSimplifyTestNames,
  prepareSimplifiedNames,
  SimplifiedTestNameFields,
  useSimplifiedTestNames,
} from "./TestNamePresentation";
import { ArrowUp, ArrowDown } from "@carbon/icons-react";
import AdditionalFieldBlockSelector from "./AdditionalFieldBlockSelector";
import {
  assignAdditionalFieldBlock,
  getAdditionalBlocks,
  getAdditionalFieldSiblings,
  moveAdditionalBlock,
  moveAdditionalField,
} from "../additionalFieldLayoutUtils";
import {
  createEmptyOption,
  FIELD_TYPE_OPTIONS,
  getAdditionalFieldTypeLabel,
  OPTION_FIELD_TYPES,
  toCodeCandidate,
} from "../additionalFieldOptionUtils.js";

const LEGACY_USER_FIELD_TYPE = "SYSTEM_USER_BIOLOGIST_SELECT";
const GENERIC_USER_FIELD_TYPE = "USER";
const USER_DISPLAY_MODE_INITIALS = "INITIALS";
const USER_DISPLAY_MODE_NAME = "NAME";
const USER_DISPLAY_MODE_BOTH = "BOTH";

const normalizeUserFieldType = (fieldType) =>
  String(fieldType || "").toUpperCase() === LEGACY_USER_FIELD_TYPE
    ? GENERIC_USER_FIELD_TYPE
    : fieldType || "TEXT";

const resolveUserProfileCodes = (fieldType, metadata) => {
  if (Array.isArray(metadata?.userProfileCodes)) {
    return metadata.userProfileCodes;
  }
  return [];
};

const resolveUserDisplayMode = (metadata) => {
  const mode = String(metadata?.userDisplayMode || "").toUpperCase();
  if (mode === USER_DISPLAY_MODE_INITIALS || mode === USER_DISPLAY_MODE_NAME) {
    return mode;
  }
  return USER_DISPLAY_MODE_BOTH;
};

export const TestStepForm = ({
  initialData,
  mode = "add",
  postCall,
  cancelCall,
}) => {
  const { notificationVisible, setNotificationVisible, addNotification } =
    useContext(NotificationContext);

  const intl = useIntl();
  const componentMounted = useRef(false);
  const formDataRef = useRef(initialData);
  const [formData, setFormData] = useState(initialData);
  const [isLoading, setIsLoading] = useState(false);
  const [ageRangeList, setAgeRangeList] = useState([]);
  const [gotSelectedAgeRangeList, setGotSelectedAgeRangeList] = useState([]);
  const [labUnitList, setLabUnitList] = useState([]);
  const [selectedLabUnitList, setSelectedLabUnitList] = useState({});
  const [panelList, setPanelList] = useState([]);
  const [panelListTag, setPanelListTag] = useState([]);
  const [uomList, setUomList] = useState([]);
  const [selectedUomList, setSelectedUomList] = useState({});
  const [resultTypeList, setResultTypeList] = useState([]);
  const [resultTypeCodes, setResultTypeCodes] = useState([]);
  const [codedResultList, setCodedResultList] = useState([]);
  const [freeResultList, setFreeResultList] = useState([]);
  const [numericResultId, setNumericResultId] = useState("");
  const [selectedResultTypeList, setSelectedResultTypeList] = useState({});
  const [sampleTypeList, setSampleTypeList] = useState([]);
  const [selectedSampleTypeList, setSelectedSampleTypeList] = useState([]);
  const [sampleTestTypeToGetTagList, setSampleTestTypeToGetTagList] = useState(
    [],
  );
  const [selectedSampleType, setSelectedSampleType] = useState([]);
  const [selectedSampleTypeResp, setSelectedSampleTypeResp] = useState([]);
  const [groupedDictionaryList, setGroupedDictionaryList] = useState([]);
  const [selectedGroupedDictionaryList, setSelectedGroupedDictionaryList] =
    useState([]);
  const [dictionaryList, setDictionaryList] = useState([]);
  const [dictionaryListTag, setDictionaryListTag] = useState([]);
  const [singleSelectDictionaryList, setSingleSelectDictionaryList] = useState(
    [],
  );
  const [multiSelectDictionaryList, setMultiSelectDictionaryList] = useState(
    [],
  );
  const [multiSelectDictionaryListTag, setMultiSelectDictionaryListTag] =
    useState([]);

  const [currentStep, setCurrentStep] = useState(0);
  const [ageRangeFields, setAgeRangeFields] = useState([0]);
  const [ageRanges, setAgeRanges] = useState([{ raw: "Infinity", unit: "Y" }]);

  const normalizeResultTypeId = (data) => {
    const next = { ...data };
    if (!next?.resultType || !Array.isArray(resultTypeCodes)) {
      return next;
    }

    const asString = String(next.resultType);
    const idMatch = resultTypeCodes.find(
      (item) => String(item.id) === asString,
    );
    if (idMatch) {
      next.resultType = String(idMatch.id);
      return next;
    }

    const codeMatch = resultTypeCodes.find((item) => item.value === asString);
    if (codeMatch) {
      next.resultType = String(codeMatch.id);
    }

    return next;
  };

  useEffect(() => {
    if (resultTypeCodes.length > 0) {
      const codedList = resultTypeCodes
        .filter((item) => ["D", "M", "C"].includes(item.value))
        .map((item) => String(item.id));
      setCodedResultList(codedList);

      const freeTextList = resultTypeCodes
        .filter((item) => ["R", "A"].includes(item.value))
        .map((item) => String(item.id));
      setFreeResultList(freeTextList);

      const numericEntry = resultTypeCodes.find((item) => item.value === "N");
      if (numericEntry) {
        setNumericResultId(String(numericEntry.id));
      }
    }
  }, [resultTypeCodes]);

  const handleNextStep = (newData, final = false) => {
    const normalizedData = normalizeResultTypeId(newData || {});
    const previousData = formDataRef.current || {};
    const mergedData = { ...previousData, ...normalizedData };
    const isAdditionalFieldsEditStep = currentStep === 2;
    if (!isAdditionalFieldsEditStep) {
      mergedData.additionalFields = Array.isArray(previousData.additionalFields)
        ? previousData.additionalFields
        : [];
    } else if (
      Array.isArray(previousData.additionalFields) &&
      previousData.additionalFields.length > 0 &&
      normalizedData.additionalFields === undefined
    ) {
      mergedData.additionalFields = previousData.additionalFields;
    }

    formDataRef.current = mergedData;
    setFormData(mergedData);

    if (!final) {
      postCall(mergedData);
    }

    const selectedResultTypeId = String(
      normalizedData?.resultType || mergedData.resultType || "",
    );
    const isResultFieldActive = mergedData.resultActive !== false;

    setCurrentStep((prev) => {
      if (prev === 3) {
        if (!isResultFieldActive) {
          return prev + 3;
        }

        if (freeResultList.includes(selectedResultTypeId)) {
          return prev + 3;
        }

        if (numericResultId === selectedResultTypeId) {
          return prev + 2;
        }

        if (codedResultList.includes(selectedResultTypeId)) {
          return prev + 1;
        }
      }

      if (prev === 4 && codedResultList.includes(selectedResultTypeId)) {
        return prev + 2;
      }

      if (prev === 5 && selectedResultTypeId === numericResultId) {
        return prev + 1;
      }

      return prev + 1;
    });
  };

  const handlePreviousStep = (newData) => {
    const previousData = formDataRef.current || {};
    const mergedData = { ...previousData, ...(newData || {}) };
    const isAdditionalFieldsEditStep = currentStep === 2;
    if (!isAdditionalFieldsEditStep) {
      mergedData.additionalFields = Array.isArray(previousData.additionalFields)
        ? previousData.additionalFields
        : [];
    } else if (
      Array.isArray(previousData.additionalFields) &&
      previousData.additionalFields.length > 0 &&
      newData?.additionalFields === undefined
    ) {
      mergedData.additionalFields = previousData.additionalFields;
    }
    formDataRef.current = mergedData;
    setFormData(mergedData);
    const selectedResultTypeId = String(
      newData?.resultType || formData.resultType || "",
    );
    const isResultFieldActive = mergedData.resultActive !== false;

    setCurrentStep((prevStep) => {
      if (prevStep === 6) {
        if (!isResultFieldActive) {
          return prevStep - 3;
        }

        if (freeResultList.includes(selectedResultTypeId)) {
          return prevStep - 3;
        }

        if (codedResultList.includes(selectedResultTypeId)) {
          return prevStep - 2;
        }

        if (selectedResultTypeId === numericResultId) {
          return prevStep - 1;
        }
      }

      if (prevStep === 5 && selectedResultTypeId === numericResultId) {
        return prevStep - 2;
      }

      return prevStep - 1;
    });
  };

  useEffect(() => {
    componentMounted.current = true;
    setIsLoading(true);
    getFromOpenElisServer(`/rest/TestAdd`, (res) => {
      if (!res) {
        setIsLoading(false);
        addNotification({
          title: intl.formatMessage({ id: "notification.title" }),
          message: intl.formatMessage({ id: "server.error.msg" }),
          kind: NotificationKinds.error,
        });
        setNotificationVisible(true);
        return;
      }
      setLabUnitList(res.labUnitList || []);
      setPanelList(res.panelList || []);
      setUomList(res.uomList || []);
      setResultTypeList(res.resultTypeList || []);
      setSampleTypeList(res.sampleTypeList || []);
      setGroupedDictionaryList(res.groupedDictionaryList || []);
      setDictionaryList(res.dictionaryList || []);
      setAgeRangeList(res.ageRangeList || []);
      setIsLoading(false);
    });
    getFromOpenElisServer(`/rest/displayList/RESULT_TYPE_CODES`, (res) => {
      setResultTypeCodes(res || []);
    });

    return () => {
      componentMounted.current = false;
      setIsLoading(false);
    };
  }, []);

  const normalizeResultLimits = (limits = []) => {
    const keyMap = {};
    const extractedAgeRanges = [];

    limits.forEach((limit) => {
      const key = `${limit.ageRange}`;

      if (!keyMap[key]) {
        const { low, high } = extractAgeRangeParts(limit.ageRange);

        extractedAgeRanges.push(high);

        keyMap[key] = {
          ageRange: low.raw?.toString(),
          highAgeRange: high.raw?.toString(),
          gender: limit.gender,
          lowNormal: limit.lowNormal,
          highNormal: limit.highNormal,
          lowNormalFemale: limit.lowNormalFemale,
          highNormalFemale: limit.highNormalFemale,
        };
      }

      if (limit.gender || limit.gender === "M" || limit.gender === "F") {
        keyMap[key].gender = true;
        keyMap[key].lowNormal = limit.lowNormal;
        keyMap[key].highNormal = limit.highNormal;
        keyMap[key].lowNormalFemale = limit.lowNormalFemale;
        keyMap[key].highNormalFemale = limit.highNormalFemale;
      }
    });

    return {
      normalizedLimits: Object.values(keyMap),
      extractedAgeRanges,
    };
  };

  useEffect(() => {
    formDataRef.current = formData;
  }, [formData]);

  useEffect(() => {
    if (mode === "edit") {
      if (
        !initialData ||
        !labUnitList.length ||
        !panelList.length ||
        !uomList.length
      )
        return;

      const selectedLabUnit = labUnitList.find(
        (item) => item.value === initialData.testSection,
      );

      const initialPanelIds = Array.isArray(initialData?.panelIds)
        ? initialData.panelIds.map((id) => String(id))
        : [];
      const selectedPanelObjects = panelList.filter(
        (panel) =>
          (initialPanelIds.length > 0 &&
            initialPanelIds.includes(String(panel.id))) ||
          initialData?.panels?.includes(panel.value),
      );

      const selectedUom = uomList.find(
        (item) => item.value === initialData.uom,
      );

      const initialSampleTypeIds = Array.isArray(initialData.sampleTypeIds)
        ? initialData.sampleTypeIds.map((id) => String(id))
        : [];
      const selectedSampleTypeFilteredObject = sampleTypeList.filter(
        (sampleType) =>
          (initialSampleTypeIds.length > 0 &&
            initialSampleTypeIds.includes(String(sampleType.id))) ||
          initialData.sampleTypes.includes(String(sampleType.value)),
      );

      selectedSampleTypeFilteredObject.forEach((sampleType) => {
        getFromOpenElisServer(
          `/rest/sample-type-tests?sampleType=${sampleType.id}`,
          (res) => {
            if (res) {
              handleSampleType(res);
            } else {
              console.error("No response received for sample type tests");
            }
          },
        );
      });

      const updatedList = [
        // ...selectedSampleTypeList,
        ...selectedSampleTypeFilteredObject,
      ];

      setSelectedSampleTypeList(updatedList);

      setSampleTestTypeToGetTagList(() =>
        // prev
        [
          // ...prev,
          ...selectedSampleTypeFilteredObject,
        ],
      );

      setSelectedSampleType((prev) => [
        ...prev,
        ...selectedSampleTypeFilteredObject,
      ]);

      if (selectedLabUnit) {
        setSelectedLabUnitList(selectedLabUnit);
      }

      setPanelListTag(
        selectedPanelObjects.map((panel) => ({
          id: panel?.id,
          value: panel?.value,
        })),
      );

      if (selectedUom) {
        setSelectedUomList(selectedUom);
      }

      const codeById = Object.fromEntries(
        resultTypeCodes.map((item) => [String(item.id), item.value]),
      );
      const mappedResultTypeByCode = resultTypeList.find(
        (type) => codeById[String(type.id)] === initialData?.resultType,
      );
      const mappedResultTypeById = resultTypeList.find(
        (type) => String(type.id) === String(initialData?.resultType),
      );
      const mappedResultType = mappedResultTypeByCode || mappedResultTypeById;
      const mappedResultTypeId = String(
        mappedResultType?.id || formData.resultType || "",
      );
      const mappedResultTypeCode = mappedResultType
        ? codeById[String(mappedResultType.id)]
        : initialData?.resultType;

      if (mappedResultType && mappedResultTypeCode) {
        setSelectedResultTypeList({
          ...mappedResultType,
          code: mappedResultTypeCode,
        });
      } else if (initialData?.resultType) {
        setSelectedResultTypeList((prev) => ({
          ...prev,
          code: initialData.resultType,
        }));
      }

      if (initialData.dictionary && Array.isArray(initialData.dictionary)) {
        const matchedDictFlat = initialData.dictionary
          .map((val) => {
            if (
              val &&
              typeof val === "object" &&
              Object.prototype.hasOwnProperty.call(val, "id")
            ) {
              const matchedById = dictionaryList.find(
                (dictItem) => String(dictItem.id) === String(val.id),
              );
              return {
                id: String(val.id),
                value: matchedById?.value || String(val.id),
                qualified: val.qualified === "Y" ? "Y" : "N",
              };
            }

            const isString = typeof val === "string";
            const valueRaw = isString ? val : (val?.value ?? "");

            const firstToken = valueRaw.trim().split(" ")[0];
            const qualified = valueRaw.toLowerCase().includes("qualifiable")
              ? "Y"
              : "N";

            const matched = dictionaryList.find((dictItem) => {
              return dictItem.value.trim() === firstToken;
            });

            return matched
              ? {
                  id: matched.id,
                  value: matched.value,
                  qualified,
                }
              : null;
          })
          .filter(Boolean);

        setSingleSelectDictionaryList(matchedDictFlat);
        setMultiSelectDictionaryList(matchedDictFlat);
        setDictionaryListTag(matchedDictFlat);
        setMultiSelectDictionaryListTag(
          matchedDictFlat.filter((d) => d.qualified === "Y"),
        );

        setFormData((prev) => ({
          ...prev,
          dictionary: matchedDictFlat.map(({ id, qualified }) => ({
            id,
            qualified,
          })),
        }));

        const extractFirst = (val) => val?.trim()?.split(" ")[0];

        const refValue = extractFirst(initialData?.dictionaryReference);
        const defaultVal = extractFirst(initialData?.defaultTestResult);

        const refMatch = dictionaryList.find((item) => {
          return item.value.trim() === refValue;
        });

        const defaultMatch = dictionaryList.find((item) => {
          return item.value.trim() === defaultVal;
        });

        if (refMatch) {
          setFormData((prev) => ({
            ...prev,
            dictionaryReference: refMatch.id,
          }));
        }

        if (defaultMatch) {
          setFormData((prev) => ({
            ...prev,
            defaultTestResult: defaultMatch.id,
          }));
        }
      }

      const { extractedAgeRanges, normalizedLimits } = normalizeResultLimits(
        initialData.resultLimits || [],
      );
      setAgeRanges(extractedAgeRanges);
      setAgeRangeFields(normalizedLimits.map((_, i) => i));

      const hydratedSampleTypes = selectedSampleTypeFilteredObject.map(
        (sampleType) => ({
          typeId: String(sampleType.id),
          tests: initialData?.testId
            ? [{ id: Number(initialData.testId) }]
            : [],
        }),
      );

      setFormData((prev) => ({
        ...prev,
        testSection: selectedLabUnit?.id || "",
        panels: selectedPanelObjects.map((panel) => ({ id: panel?.id })),
        uom: selectedUom?.id || "",
        sampleTypes: hydratedSampleTypes,
        resultType: mappedResultTypeId || prev.resultType || "",
        resultLimits: normalizedLimits,
      }));
    }
  }, [
    initialData,
    mode,
    labUnitList,
    panelList,
    uomList,
    sampleTypeList,
    resultTypeList,
    resultTypeCodes,
    dictionaryList,
  ]);

  useEffect(() => {
    if (selectedSampleType.length === 0) return;

    const fetchSampleTypeData = async (id) => {
      return new Promise((resolve, reject) => {
        try {
          getFromOpenElisServer(
            `/rest/sample-type-tests?sampleType=${id}`,
            (res) => {
              if (res) {
                handleSampleType(res);
                resolve(res);
              } else {
                reject(new Error("No response received"));
              }
            },
          );
        } catch (error) {
          console.error(`Error fetching data for sample type ${id}:`, error);
          reject(error);
        }
      });
    };

    const fetchAllSampleTypesData = async () => {
      try {
        await Promise.all(
          selectedSampleType.map((sampleType) =>
            fetchSampleTypeData(sampleType.id),
          ),
        );
      } catch (error) {
        console.error("Error fetching all sample types:", error);
      }
    };

    fetchAllSampleTypesData();
  }, [selectedSampleType]);

  const handleSampleType = (res) => {
    const selectedSampleTypeIds = selectedSampleType.map((type) => type.id);

    const isInSelectedSampleType = selectedSampleTypeIds.includes(
      res.sampleTypeId,
    );

    const extraTestItem = {
      id: formData.testId || "0",
      name: formData.testNameEnglish || formData.testNameFrench,
      userBenchChoice: false,
    };

    const alreadyContainsDefault = res.tests?.some(
      (t) =>
        (t.name || "").trim().toLowerCase() ===
          (formData.testNameEnglish || "").trim().toLowerCase() ||
        (t.name || "").trim().toLowerCase() ===
          (formData.testNameFrench || "").trim().toLowerCase(),
    );

    const hasTestIdMatch = res.tests?.some(
      (t) => String(t.id) === String(initialData.testId),
    );

    const updatedTests = (() => {
      if (hasTestIdMatch) {
        return res.tests.map((t) =>
          String(t.id) === String(initialData.testId)
            ? {
                ...t,
                name: formData.testNameEnglish || formData.testNameFrench,
              }
            : t,
        );
      } else {
        return mode === "edit" && alreadyContainsDefault
          ? [...(res.tests || [])]
          : [...(res.tests || []), extraTestItem];
      }
    })();

    setSelectedSampleTypeResp((prev) => {
      const isAlreadyPresent = prev.some(
        (item) => item.sampleTypeId === res.sampleTypeId,
      );

      let updated;

      if (isInSelectedSampleType && !isAlreadyPresent) {
        updated = [
          ...prev,
          {
            ...res,
            tests: updatedTests,
          },
        ];
      } else if (!isInSelectedSampleType) {
        updated = prev.filter((item) => item.sampleTypeId !== res.sampleTypeId);
      } else {
        updated = prev;
      }
      return updated;
    });
  };

  useEffect(() => {
    if (!initialData?.testId) return;

    setSelectedSampleTypeResp((prevList) => {
      return prevList.map((item) => ({
        ...item,
        tests: (item.tests || []).map((t) =>
          String(t.id) === String(initialData.testId)
            ? {
                ...t,
                name: formData.testNameEnglish || formData.testNameFrench,
              }
            : t,
        ),
      }));
    });
  }, [formData.testNameEnglish, formData.testNameFrench]);

  const steps = [
    <StepOneTestNameAndTestSection
      key="step-1"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      labUnitList={labUnitList}
      setLabUnitList={setLabUnitList}
      selectedLabUnitId={selectedLabUnitList}
      setSelectedLabUnitList={setSelectedLabUnitList}
      cancelCall={cancelCall}
    />,
    <StepTwoTestPanelAndUom
      key="step-2"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      panelList={panelList}
      setPanelList={setPanelList}
      uomList={uomList}
      setUomList={setUomList}
      panelListTag={panelListTag}
      setPanelListTag={setPanelListTag}
      selectedUomList={selectedUomList}
      setSelectedUomList={setSelectedUomList}
    />,
    <StepThreeTestResultTypeAndLoinc
      key="step-3"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      resultTypeList={resultTypeList}
      resultTypeCodes={resultTypeCodes}
      setSelectedResultTypeList={setSelectedResultTypeList}
    />,
    <StepFourSelectSampleTypeAndTestDisplayOrder
      key="step-4"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      sampleTypeList={sampleTypeList}
      setSampleTypeList={setSampleTypeList}
      selectedSampleTypeList={selectedSampleTypeList}
      setSelectedSampleTypeList={setSelectedSampleTypeList}
      sampleTestTypeToGetTagList={sampleTestTypeToGetTagList}
      setSampleTestTypeToGetTagList={setSampleTestTypeToGetTagList}
      selectedSampleType={selectedSampleType}
      setSelectedSampleType={setSelectedSampleType}
      selectedSampleTypeResp={selectedSampleTypeResp}
      setSelectedSampleTypeResp={setSelectedSampleTypeResp}
      currentStep={currentStep}
    />,
    <StepFiveSelectListOptionsAndResultOrder
      key="step-5"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      groupedDictionaryList={groupedDictionaryList}
      setGroupedDictionaryList={setGroupedDictionaryList}
      selectedGroupedDictionaryList={selectedGroupedDictionaryList}
      setSelectedGroupedDictionaryList={setSelectedGroupedDictionaryList}
      dictionaryList={dictionaryList}
      setDictionaryList={setDictionaryList}
      dictionaryListTag={dictionaryListTag}
      resultTypeList={resultTypeList}
      resultTypeCodes={resultTypeCodes}
      setDictionaryListTag={setDictionaryListTag}
      selectedResultTypeList={selectedResultTypeList}
      setSelectedResultTypeList={setSelectedResultTypeList}
      singleSelectDictionaryList={singleSelectDictionaryList}
      setSingleSelectDictionaryList={setSingleSelectDictionaryList}
      multiSelectDictionaryList={multiSelectDictionaryList}
      setMultiSelectDictionaryList={setMultiSelectDictionaryList}
      multiSelectDictionaryListTag={multiSelectDictionaryListTag}
      setMultiSelectDictionaryListTag={setMultiSelectDictionaryListTag}
      currentStep={currentStep}
      setCurrentStep={setCurrentStep}
    />,
    <StepSixSelectRangeAgeRangeAndSignificantDigits
      key="step-6"
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      selectedResultTypeList={selectedResultTypeList}
      ageRangeList={ageRangeList}
      setAgeRangeList={setAgeRangeList}
      gotSelectedAgeRangeList={gotSelectedAgeRangeList}
      setGotSelectedAgeRangeList={setGotSelectedAgeRangeList}
      currentStep={currentStep}
      setCurrentStep={setCurrentStep}
      ageRangeFields={ageRangeFields}
      setAgeRangeFields={setAgeRangeFields}
      ageRanges={ageRanges}
      setAgeRanges={setAgeRanges}
      mode={mode}
    />,
    <StepSevenFinalDisplayAndSaveConfirmation
      key="step-7"
      resultTypeCodes={resultTypeCodes}
      formData={formData}
      setFormData={setFormData}
      handleNextStep={handleNextStep}
      handlePreviousStep={handlePreviousStep}
      panelListTag={panelListTag}
      setPanelListTag={setPanelListTag}
      selectedUomList={selectedUomList}
      setSelectedUomList={setSelectedUomList}
      selectedLabUnitList={selectedLabUnitList}
      setSelectedLabUnitList={setSelectedLabUnitList}
      selectedResultTypeList={selectedResultTypeList}
      setSelectedResultTypeList={setSelectedResultTypeList}
      selectedSampleTypeList={selectedSampleTypeList}
      setSelectedSampleTypeList={setSelectedSampleTypeList}
      sampleTestTypeToGetTagList={sampleTestTypeToGetTagList}
      setSampleTestTypeToGetTagList={setSampleTestTypeToGetTagList}
      selectedSampleType={selectedSampleType}
      setSelectedSampleType={setSelectedSampleType}
      selectedSampleTypeResp={selectedSampleTypeResp}
      setSelectedSampleTypeResp={setSelectedSampleTypeResp}
      dictionaryListTag={dictionaryListTag}
      setDictionaryListTag={setDictionaryListTag}
      singleSelectDictionaryList={singleSelectDictionaryList}
      setSingleSelectDictionaryList={setSingleSelectDictionaryList}
      multiSelectDictionaryList={multiSelectDictionaryList}
      setMultiSelectDictionaryList={setMultiSelectDictionaryList}
      multiSelectDictionaryListTag={multiSelectDictionaryListTag}
      setMultiSelectDictionaryListTag={setMultiSelectDictionaryListTag}
      ageRangeList={ageRangeList}
      setAgeRangeList={setAgeRangeList}
      gotSelectedAgeRangeList={gotSelectedAgeRangeList}
      setGotSelectedAgeRangeList={setGotSelectedAgeRangeList}
      currentStep={currentStep}
    />,
  ];

  if (isLoading) {
    return (
      <>
        <Loading />
      </>
    );
  }

  return (
    <>
      <Grid fullWidth={true}>
        <Column lg={16} md={8} sm={4}>
          {currentStep !== 6 && (
            <CustomTestDataDisplay
              testToDisplay={{
                localization: {
                  english: formData.testNameEnglish,
                  french: formData.testNameFrench,
                },
                testUnit: labUnitList.find(
                  (unit) => String(unit.id) === String(formData.testSection),
                )?.value,
                sampleType: selectedSampleTypeList
                  .map((sample) => sample.value)
                  .join(", "),
              }}
            />
          )}
          <div>{steps[currentStep]}</div>
          <br />
          <hr />
          <br />
        </Column>
      </Grid>
    </>
  );
};

export const StepOneTestNameAndTestSection = ({
  formData,
  setFormData,
  handleNextStep,
  labUnitList,
  setLabUnitList,
  selectedLabUnitId,
  setSelectedLabUnitList,
  cancelCall,
}) => {
  const intl = useIntl();
  const simplifiedNames = useSimplifiedTestNames();
  const useSingleName = simplifiedNames && canSimplifyTestNames(formData);

  const handleSubmit = (values) => {
    handleNextStep(values, true);
  };

  return (
    <>
      <Formik
        initialValues={
          useSingleName ? prepareSimplifiedNames(formData) : formData
        }
        enableReinitialize={true}
        validationSchema={Yup.object({
          testSection: Yup.string()
            .required(intl.formatMessage({ id: "test.names.sectionRequired" }))
            .notOneOf(
              ["0"],
              intl.formatMessage({ id: "test.names.sectionRequired" }),
            ),
          testNameEnglish: Yup.string()
            .max(255, intl.formatMessage({ id: "test.names.tooLong" }))
            .required(intl.formatMessage({ id: "test.names.required" })),
          testNameFrench: Yup.string()
            .max(255, intl.formatMessage({ id: "test.names.tooLong" }))
            .required(intl.formatMessage({ id: "test.names.required" })),
          testReportNameEnglish: Yup.string()
            .max(255, intl.formatMessage({ id: "test.names.tooLong" }))
            .required(intl.formatMessage({ id: "test.names.reportRequired" })),
          testReportNameFrench: Yup.string()
            .max(255, intl.formatMessage({ id: "test.names.tooLong" }))
            .required(intl.formatMessage({ id: "test.names.reportRequired" })),
        })}
        validateOnChange={true}
        validateOnBlur={true}
        onSubmit={(values, actions) => {
          handleSubmit(values);
          actions.setSubmitting(false);
        }}
      >
        {({
          values,
          handleChange,
          handleBlur,
          touched,
          errors,
          setFieldValue,
        }) => {
          const copyInputValuesFromTestNameEnFr = (values) => {
            setFieldValue("testReportNameEnglish", values.testNameEnglish);
            setFieldValue("testReportNameFrench", values.testNameFrench);
          };

          const handelTestSectionSelect = (e) => {
            setFieldValue("testSection", e.target.value);

            const selectedLabUnitObject = labUnitList.find(
              (item) => item.id === e.target.value,
            );

            if (selectedLabUnitObject) {
              setSelectedLabUnitList(selectedLabUnitObject);
            }
          };

          return (
            <Form>
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <div>
                    <>
                      <FormattedMessage id="test.section.label" />
                      <span style={{ color: "red" }}>*</span>
                    </>
                    <br />
                    <Select
                      id={`select-test-section`}
                      hideLabel
                      required
                      invalid={touched.testSection && !!errors.testSection}
                      invalidText={touched.testSection && errors.testSection}
                      name="testSection"
                      onChange={handelTestSectionSelect}
                      onBlur={handleBlur}
                      value={values.testSection}
                    >
                      <SelectItem
                        value="0"
                        text={intl.formatMessage({
                          id: "field.select.testSection",
                          defaultMessage: "Select Test Section",
                        })}
                      />
                      {labUnitList?.map((test) => (
                        <SelectItem
                          key={test.id}
                          value={test.id}
                          text={`${test.value}`}
                        />
                      ))}
                    </Select>
                  </div>
                  <br />
                  {useSingleName ? (
                    <SimplifiedTestNameFields
                      key={JSON.stringify([
                        formData.testNameEnglish,
                        formData.testReportNameEnglish,
                      ])}
                    />
                  ) : (
                    <>
                      <div>
                        <>
                          <FormattedMessage id="sample.entry.project.testName" />
                          <span style={{ color: "red" }}>*</span>
                        </>
                        <br />
                        <br />
                        <FormattedMessage id="english.label" />
                        <br />
                        <TextInput
                          labelText=""
                          id="testNameEn"
                          name="testNameEnglish"
                          value={values.testNameEnglish}
                          onChange={handleChange}
                          onBlur={handleBlur}
                          required
                          invalid={
                            touched.testNameEnglish && !!errors.testNameEnglish
                          }
                          invalidText={
                            touched.testNameEnglish && errors.testNameEnglish
                          }
                        />
                        <br />
                        <FormattedMessage id="french.label" />
                        <br />
                        <TextInput
                          labelText=""
                          id="testNameFr"
                          name="testNameFrench"
                          value={values.testNameFrench}
                          onChange={handleChange}
                          onBlur={handleBlur}
                          required
                          invalid={
                            touched.testNameFrench && !!errors.testNameFrench
                          }
                          invalidText={
                            touched.testNameFrench && errors.testNameFrench
                          }
                        />
                      </div>
                      <br />
                      <div>
                        <>
                          <FormattedMessage id="reporting.label.testName" />
                          <span style={{ color: "red" }}>*</span>
                        </>
                        <br />
                        <br />
                        <Button
                          kind="tertiary"
                          onClick={() => {
                            copyInputValuesFromTestNameEnFr(values);
                          }}
                          type="button"
                        >
                          <FormattedMessage id="test.add.copy.name" />
                        </Button>
                        <br />
                        <br />
                        <FormattedMessage id="english.label" />
                        <br />
                        <TextInput
                          labelText=""
                          id="reportingTestNameEn"
                          name="testReportNameEnglish"
                          value={values.testReportNameEnglish}
                          onChange={handleChange}
                          onBlur={handleBlur}
                          required
                          invalid={
                            touched.testReportNameEnglish &&
                            !!errors.testReportNameEnglish
                          }
                          invalidText={
                            touched.testReportNameEnglish &&
                            errors.testReportNameEnglish
                          }
                        />
                        <br />
                        <FormattedMessage id="french.label" />
                        <br />
                        <TextInput
                          labelText=""
                          id="reportingTestNameFr"
                          name="testReportNameFrench"
                          value={values.testReportNameFrench}
                          onChange={handleChange}
                          onBlur={handleBlur}
                          required
                          invalid={
                            touched.testReportNameFrench &&
                            !!errors.testReportNameFrench
                          }
                          invalidText={
                            touched.testReportNameFrench &&
                            errors.testReportNameFrench
                          }
                        />
                      </div>
                    </>
                  )}
                </Column>
              </Grid>
              <br />
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <Button type="submit">
                    <FormattedMessage id="next.action.button" />
                  </Button>{" "}
                  <Button
                    onClick={() => {
                      if (cancelCall) {
                        cancelCall();
                      } else {
                        window.location.reload();
                      }
                    }}
                    kind="tertiary"
                    type="button"
                  >
                    <FormattedMessage id="label.button.cancel" />
                  </Button>
                </Column>
              </Grid>
            </Form>
          );
        }}
      </Formik>
    </>
  );
};

export const StepTwoTestPanelAndUom = ({
  handleNextStep,
  handlePreviousStep,
  panelList,
  setPanelList,
  uomList,
  setUomList,
  panelListTag,
  setPanelListTag,
  formData,
  selectedUomList,
  setSelectedUomList,
}) => {
  const intl = useIntl();

  const handleSubmit = (values) => {
    handleNextStep(values, true);
  };

  return (
    <>
      <Formik
        initialValues={formData}
        validationSchema={Yup.object({
          panels: Yup.array()
            // .min(1, "At least one panel must be selected")
            .of(
              Yup.object().shape({
                id: Yup.string()
                  .required("Panel ID is required")
                  .oneOf(
                    panelList.map((item) => item.id),
                    "Please select a valid panel",
                  ),
              }),
            )
            .notOneOf(
              [Yup.array().of(Yup.object().shape({ id: "0" }))],
              "Please select a valid panel",
            )
            .nullable(),
          uom: Yup.string().notOneOf(
            ["0", ""],
            "Please select a valid unit of measurement",
          ),
          // .required("Unit of measurement is required"),
        })}
        enableReinitialize={true}
        validateOnChange={true}
        validateOnBlur={true}
        onSubmit={(values, actions) => {
          handleSubmit(values);
          actions.setSubmitting(false);
        }}
      >
        {({
          values,
          handleChange,
          handleBlur,
          touched,
          errors,
          setFieldValue,
        }) => {
          const handelPanelSelectSetTag = (e) => {
            const selectedId = e.target.value;
            const selectedPanelObject = panelList.find(
              (item) => item?.id === selectedId,
            );
            if (!selectedPanelObject) return;

            setPanelListTag((tags) =>
              tags.some((tag) => tag.id === selectedId)
                ? tags
                : [
                    ...tags,
                    {
                      id: selectedPanelObject.id,
                      value: selectedPanelObject.value,
                    },
                  ],
            );

            const isAlreadyInValuesPanels = Array.isArray(values.panels)
              ? values.panels.find(
                  (panel) => String(panel?.id) === String(selectedId),
                )
              : false;

            if (!isAlreadyInValuesPanels) {
              setFieldValue("panels", [...values.panels, { id: selectedId }]);
            }

            // setPanelList((panels) => panels.filter((p) => p.id !== selectedId));
          };

          const handlePanelRemoveTag = (idToRemove) => {
            const isPresentInValuesPanels = values.panels.find(
              (panel) => panel?.id === idToRemove,
            );

            if (!isPresentInValuesPanels) return;

            setPanelListTag((tags) =>
              tags.filter((tag) => tag.id !== idToRemove),
            );

            setFieldValue(
              "panels",
              values.panels.filter((p) => String(p.id) !== String(idToRemove)),
            );

            // const idToReAddObject = panelList.find(
            //   (panel) => panel.id === idToRemove,
            // );

            // if (idToReAddObject) {
            //   setPanelList((prevPanels) => {
            //     const exists = prevPanels.some((p) => p.id === idToRemove);
            //     if (exists) return prevPanels;
            //     return [...prevPanels, idToReAddObject].sort((a, b) =>
            //       a.value.localeCompare(b.value),
            //     );
            //   });
            // }
          };

          const handelUomSelect = (e) => {
            const selectedUomObject = uomList.find(
              (item) => item.id === e.target.value,
            );

            setFieldValue("uom", e.target.value);

            if (selectedUomObject) {
              setSelectedUomList(selectedUomObject);
            }
          };

          return (
            <Form>
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <FormattedMessage id="field.panel" />
                  <Select
                    onBlur={handleBlur}
                    id={`select-panel`}
                    name="panels"
                    onChange={(e) => {
                      handelPanelSelectSetTag(e);
                    }}
                    hideLabel
                    required
                    invalid={touched.panels && !!errors.panels}
                    invalidText={touched.panels && errors.panels}
                  >
                    <SelectItem
                      value="0"
                      text={intl.formatMessage({
                        id: "input.placeholder.selectPanel",
                        defaultMessage: "Select Panel",
                      })}
                    />
                    {panelList?.map((test) => (
                      <SelectItem
                        key={test.id}
                        value={test.id}
                        text={`${test.value}`}
                      />
                    ))}
                  </Select>
                  <br />
                  {panelListTag && panelListTag.length ? (
                    <div style={{ marginBottom: "1.188rem" }}>
                      <>
                        {panelListTag.map((panel) => (
                          <Tag
                            filter
                            key={`panelTags_${panel.id}`}
                            onClose={() => handlePanelRemoveTag(panel.id)}
                            style={{ marginRight: "0.5rem" }}
                            type={"green"}
                          >
                            {panel.value}
                          </Tag>
                        ))}
                      </>
                    </div>
                  ) : (
                    <></>
                  )}
                  <br />
                  <FormattedMessage id="field.uom" />
                  <Select
                    onBlur={handleBlur}
                    onChange={(e) => {
                      handelUomSelect(e);
                    }}
                    id={`select-uom`}
                    name="uom"
                    hideLabel
                    invalid={touched.uom && !!errors.uom}
                    invalidText={touched.uom && errors.uom}
                    value={values.uom}
                  >
                    <SelectItem
                      value="0"
                      text={intl.formatMessage({
                        id: "input.placeholder.selectUom",
                        defaultMessage: "Select Unit Of Measurement",
                      })}
                    />
                    {uomList?.map((test) => (
                      <SelectItem
                        key={test.id}
                        value={test.id}
                        text={`${test.value}`}
                      />
                    ))}
                  </Select>
                </Column>
              </Grid>
              <br />
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <Button type="submit">
                    <FormattedMessage id="next.action.button" />
                  </Button>{" "}
                  <Button
                    onClick={() => handlePreviousStep(values)}
                    kind="tertiary"
                    type="button"
                  >
                    <FormattedMessage id="back.action.button" />
                  </Button>
                </Column>
              </Grid>
            </Form>
          );
        }}
      </Formik>
    </>
  );
};

export const StepThreeTestResultTypeAndLoinc = ({
  formData,
  handleNextStep,
  handlePreviousStep,
  resultTypeList,
  resultTypeCodes,
  setSelectedResultTypeList,
}) => {
  const intl = useIntl();
  const { setNotificationVisible, addNotification } =
    useContext(NotificationContext);
  const additionalFieldsEndRef = useRef(null);
  const entryScopeOptions = ["OFFICIAL", "PRELIMINARY"];
  const optionBasedTypes = OPTION_FIELD_TYPES;
  const defaultOfficialBlock = intl.formatMessage({
    id: "test.additionalFields.block.defaultOfficial",
    defaultMessage: "Official",
  });
  const defaultPreliminaryBlock = intl.formatMessage({
    id: "test.additionalFields.block.defaultPreliminary",
    defaultMessage: "Preliminary",
  });
  const [editingAdditionalFieldIndexes, setEditingAdditionalFieldIndexes] =
    useState([]);
  const [pendingBlockNames, setPendingBlockNames] = useState({});
  const [confirmedAdditionalFieldIndexes, setConfirmedAdditionalFieldIndexes] =
    useState(() => (formData?.additionalFields || []).map((_, index) => index));
  const hideUncheckedStatusToggles = Boolean(formData?.testId);

  useEffect(() => {
    setEditingAdditionalFieldIndexes([]);
    setPendingBlockNames({});
    setConfirmedAdditionalFieldIndexes(
      (formData?.additionalFields || []).map((_, index) => index),
    );
  }, [formData?.testId]);

  const normalizeAdditionalFieldKey = (field = {}) => {
    const source = (field.fieldKey || field.displayName || "").trim();
    const normalized = source
      .toLowerCase()
      .replace(/[^a-z0-9_-]/g, "_")
      .replace(/_+/g, "_")
      .replace(/^_+/, "")
      .slice(0, 80);
    return normalized;
  };

  const parseFieldMetadata = (metadataJson) => {
    if (!metadataJson || typeof metadataJson !== "string") {
      return {};
    }
    try {
      const parsed = JSON.parse(metadataJson);
      return parsed && typeof parsed === "object" ? parsed : {};
    } catch (e) {
      return {};
    }
  };

  const sanitizeEntryScope = (scopeValue) => {
    const normalized = String(scopeValue || "").toUpperCase();
    return normalized === "PRELIMINARY" ? "PRELIMINARY" : "OFFICIAL";
  };

  const resolveDefaultBlockName = (scope) =>
    scope === "PRELIMINARY" ? defaultPreliminaryBlock : defaultOfficialBlock;

  const resolveResultTypeCode = (resultTypeId) => {
    const match = resultTypeCodes.find(
      (item) => String(item.id) === String(resultTypeId || ""),
    );
    return String(match?.value || "");
  };

  const parsePositiveSortOrder = (value, fallbackValue) => {
    const parsedValue = Number.parseInt(value, 10);
    return Number.isFinite(parsedValue) && parsedValue > 0
      ? parsedValue
      : fallbackValue;
  };

  const resolveBooleanOverride = (fieldValue, metadataValue) =>
    typeof fieldValue === "boolean" ? fieldValue : metadataValue === true;

  const resolveFieldMetadata = (field = {}, fallbackOrders = {}) => {
    const parsedMetadata = parseFieldMetadata(field.metadataJson);
    const entryScope = sanitizeEntryScope(
      field.entryScope || parsedMetadata.entryScope,
    );
    const blockNameRaw =
      field.blockName ?? parsedMetadata.resultBlock ?? parsedMetadata.blockName;
    const blockName =
      typeof blockNameRaw === "string" && blockNameRaw.trim().length > 0
        ? blockNameRaw.trim()
        : resolveDefaultBlockName(entryScope);
    const includeInValidationRaw =
      field.includeInValidation ?? parsedMetadata.includeInValidation;
    const includeInValidation =
      typeof includeInValidationRaw === "boolean"
        ? includeInValidationRaw
        : entryScope === "PRELIMINARY"
          ? false
          : true;
    const blockSortOrder = parsePositiveSortOrder(
      field.blockSortOrder ?? parsedMetadata.blockSortOrder,
      fallbackOrders.blockSortOrder || 1,
    );
    const fieldSortOrder = parsePositiveSortOrder(
      field.fieldSortOrder ??
        field.sortOrder ??
        parsedMetadata.fieldSortOrder ??
        parsedMetadata.sortOrder,
      fallbackOrders.fieldSortOrder || 1,
    );
    const tubeSelectorMetadata =
      parsedMetadata?.tubeSelector &&
      typeof parsedMetadata.tubeSelector === "object"
        ? parsedMetadata.tubeSelector
        : {};
    const tubeBlockMetadata =
      parsedMetadata?.tubeBlock && typeof parsedMetadata.tubeBlock === "object"
        ? parsedMetadata.tubeBlock
        : {};
    const tubeSelectorMin = Number.parseInt(
      field.tubeSelectorMin ?? tubeSelectorMetadata.min,
      10,
    );
    const tubeSelectorMax = Number.parseInt(
      field.tubeSelectorMax ?? tubeSelectorMetadata.max,
      10,
    );
    const tubeActivationCount = Number.parseInt(
      field.tubeActivationCount ?? tubeBlockMetadata.activationCount,
      10,
    );
    const userProfileCodes = resolveUserProfileCodes(
      field.fieldType,
      parsedMetadata,
    );

    return {
      blockName,
      entryScope,
      includeInValidation,
      blockSortOrder,
      fieldSortOrder,
      tubeSelectorEnabled: resolveBooleanOverride(
        field.tubeSelectorEnabled,
        parsedMetadata?.tubeSelector?.enabled,
      ),
      tubeSelectorMin:
        Number.isFinite(tubeSelectorMin) && tubeSelectorMin > 0
          ? String(tubeSelectorMin)
          : "1",
      tubeSelectorMax:
        Number.isFinite(tubeSelectorMax) && tubeSelectorMax > 0
          ? String(tubeSelectorMax)
          : "2",
      tubeActivationCount:
        Number.isFinite(tubeActivationCount) && tubeActivationCount > 0
          ? String(tubeActivationCount)
          : "",
      tubeQuantitySource: resolveBooleanOverride(
        field.tubeQuantitySource,
        parsedMetadata?.tubeQuantitySource,
      ),
      tubeLabelEnabled: resolveBooleanOverride(
        field.tubeLabelEnabled,
        parsedMetadata?.tubeLabel?.enabled,
      ),
      childTubeUsageBlockEnabled: resolveBooleanOverride(
        field.childTubeUsageBlockEnabled,
        parsedMetadata?.tubeUsage?.childBlockEnabled,
      ),
      userTask:
        field.userTask || userTaskFromMetadata(parsedMetadata, "results"),
      userProfileCodes,
      userDisplayMode: resolveUserDisplayMode(parsedMetadata),
    };
  };

  const parseCsvValues = (value) => {
    if (Array.isArray(value)) {
      return value
        .map((entry) => String(entry || "").trim())
        .filter((entry) => entry.length > 0);
    }
    return String(value || "")
      .split(",")
      .map((entry) => entry.trim())
      .filter((entry) => entry.length > 0);
  };

  const resolveDocumentSettings = (field = {}) => {
    const parsedMetadata = parseFieldMetadata(field.metadataJson);
    const metadataDocument = parsedMetadata?.document || {};
    const acceptedValues = Array.isArray(metadataDocument.accept)
      ? metadataDocument.accept
      : [];
    const metadataMaxSize =
      metadataDocument.maxSizeMb == null
        ? ""
        : String(metadataDocument.maxSizeMb);

    return {
      documentAccept:
        field.documentAccept != null
          ? String(field.documentAccept)
          : acceptedValues.join(","),
      documentMaxSizeMb:
        field.documentMaxSizeMb != null
          ? String(field.documentMaxSizeMb)
          : metadataMaxSize,
    };
  };

  const buildFieldMetadataJson = (field = {}) => {
    const parsedMetadata = parseFieldMetadata(field.metadataJson);
    const resolved = resolveFieldMetadata(field);
    const metadata = {
      ...parsedMetadata,
      resultBlock: resolved.blockName,
      entryScope: resolved.entryScope,
      includeInValidation: resolved.includeInValidation,
      blockSortOrder: resolved.blockSortOrder,
      fieldSortOrder: resolved.fieldSortOrder,
    };

    if (field.active === false) {
      metadata.active = false;
    } else if (metadata.active === false) {
      delete metadata.active;
    }

    if (String(field.fieldType || "").toUpperCase() === "DOCUMENT") {
      const acceptedMimeTypes = parseCsvValues(field.documentAccept);
      const maxSizeMb = Number.parseInt(field.documentMaxSizeMb, 10);
      const documentMetadata = {};
      if (acceptedMimeTypes.length > 0) {
        documentMetadata.accept = acceptedMimeTypes;
      }
      if (Number.isFinite(maxSizeMb) && maxSizeMb > 0) {
        documentMetadata.maxSizeMb = maxSizeMb;
      }
      if (Object.keys(documentMetadata).length > 0) {
        metadata.document = documentMetadata;
      } else if (metadata.document) {
        delete metadata.document;
      }
    } else if (metadata.document) {
      delete metadata.document;
    }

    if (
      String(field.fieldType || "").toUpperCase() === "NUMBER" &&
      resolved.tubeSelectorEnabled
    ) {
      metadata.tubeSelector = {
        enabled: true,
        min: parsePositiveSortOrder(resolved.tubeSelectorMin, 1),
        max: parsePositiveSortOrder(resolved.tubeSelectorMax, 2),
      };
    } else if (metadata.tubeSelector) {
      delete metadata.tubeSelector;
    }

    if (String(field.tubeActivationCount || "").trim()) {
      metadata.tubeBlock = {
        enabled: true,
        activationCount: parsePositiveSortOrder(
          resolved.tubeActivationCount,
          1,
        ),
      };
    } else if (metadata.tubeBlock) {
      delete metadata.tubeBlock;
    }

    if (
      String(field.fieldType || "").toUpperCase() === "NUMBER" &&
      resolved.tubeQuantitySource
    ) {
      metadata.tubeQuantitySource = true;
    } else if (metadata.tubeQuantitySource) {
      delete metadata.tubeQuantitySource;
    }

    if (resolved.tubeLabelEnabled === true) {
      metadata.tubeLabel = {
        enabled: true,
      };
    } else if (metadata.tubeLabel) {
      delete metadata.tubeLabel;
    }

    if (resolved.childTubeUsageBlockEnabled === true) {
      metadata.tubeUsage = {
        ...(metadata.tubeUsage && typeof metadata.tubeUsage === "object"
          ? metadata.tubeUsage
          : {}),
        childBlockEnabled: true,
      };
    } else if (metadata.tubeUsage) {
      delete metadata.tubeUsage;
    }

    if (String(field.fieldType || "").toUpperCase() === "USER") {
      delete metadata.userProfileCodes;
      Object.assign(
        metadata,
        field.userTask || userTaskFromMetadata(null, "results"),
      );
      metadata.userDisplayMode =
        field.userDisplayMode || USER_DISPLAY_MODE_BOTH;
    } else if (metadata.userProfileCodes) {
      delete metadata.userProfileCodes;
      delete metadata.userDisplayMode;
    } else if (metadata.userDisplayMode) {
      delete metadata.userDisplayMode;
    }

    return JSON.stringify({
      ...metadata,
    });
  };

  const buildResultDisplayConfigJson = (values = {}) => {
    const entryScope = sanitizeEntryScope(values.resultEntryScope);
    const blockName =
      typeof values.resultBlockName === "string" &&
      values.resultBlockName.trim().length > 0
        ? values.resultBlockName.trim()
        : resolveDefaultBlockName(entryScope);
    const metadata = {
      resultBlock: blockName,
      entryScope,
      blockSortOrder: parsePositiveSortOrder(values.resultBlockSortOrder, 1),
      fieldSortOrder: parsePositiveSortOrder(values.resultFieldSortOrder, 1),
    };
    if (values.resultActive === false) {
      metadata.active = false;
    }
    if (values.resultTubeSelectorEnabled === true) {
      metadata.tubeSelector = {
        enabled: true,
        min: parsePositiveSortOrder(values.resultTubeSelectorMin, 1),
        max: parsePositiveSortOrder(values.resultTubeSelectorMax, 2),
      };
    }
    if (String(values.resultTubeActivationCount || "").trim()) {
      metadata.tubeBlock = {
        enabled: true,
        activationCount: parsePositiveSortOrder(
          values.resultTubeActivationCount,
          1,
        ),
      };
    }
    if (
      resolveResultTypeCode(values.resultType) === "N" &&
      values.resultTubeQuantitySource === true
    ) {
      metadata.tubeQuantitySource = true;
    }
    if (values.resultTubeLabelEnabled === true) {
      metadata.tubeLabel = {
        enabled: true,
      };
    }
    if (values.resultChildTubeUsageBlockEnabled === true) {
      metadata.tubeUsage = {
        ...(metadata.tubeUsage && typeof metadata.tubeUsage === "object"
          ? metadata.tubeUsage
          : {}),
        childBlockEnabled: true,
      };
    }
    return JSON.stringify(metadata);
  };

  const buildTouchedShape = (value) => {
    if (Array.isArray(value)) {
      return value.map((entry) => buildTouchedShape(entry));
    }
    if (value && typeof value === "object") {
      return Object.keys(value).reduce((accumulator, key) => {
        accumulator[key] = buildTouchedShape(value[key]);
        return accumulator;
      }, {});
    }
    return true;
  };

  const collectErrorMessages = (errorValue, bucket = []) => {
    if (!errorValue) {
      return bucket;
    }
    if (typeof errorValue === "string") {
      bucket.push(errorValue);
      return bucket;
    }
    if (Array.isArray(errorValue)) {
      errorValue.forEach((entry) => collectErrorMessages(entry, bucket));
      return bucket;
    }
    if (typeof errorValue === "object") {
      Object.values(errorValue).forEach((entry) =>
        collectErrorMessages(entry, bucket),
      );
    }
    return bucket;
  };

  const normalizeAdditionalFieldsForDisplay = (fields) => {
    const source = Array.isArray(fields) ? fields : [];
    const blockSortOrderByKey = new Map();
    let nextBlockSortOrder = 1;
    return source.map((field, index) => {
      const parsedMetadata = parseFieldMetadata(field.metadataJson);
      const explicitBlockSortOrder = parsePositiveSortOrder(
        parsedMetadata.blockSortOrder,
        0,
      );
      const initialResolved = resolveFieldMetadata(field, {
        fieldSortOrder: index + 1,
      });
      const blockKey = String(initialResolved.blockName || "").trim();
      if (!blockSortOrderByKey.has(blockKey)) {
        blockSortOrderByKey.set(
          blockKey,
          explicitBlockSortOrder || nextBlockSortOrder,
        );
        nextBlockSortOrder += 1;
      }
      const resolved = resolveFieldMetadata(field, {
        blockSortOrder: blockSortOrderByKey.get(blockKey),
        fieldSortOrder: index + 1,
      });
      const documentSettings = resolveDocumentSettings(field);
      return {
        ...field,
        fieldType: normalizeUserFieldType(field?.fieldType),
        ...resolved,
        ...documentSettings,
      };
    });
  };

  const sortAdditionalFieldEntries = (entries) =>
    [...entries].sort((left, right) => {
      const leftField = left?.field || {};
      const rightField = right?.field || {};
      if (leftField.blockSortOrder !== rightField.blockSortOrder) {
        return leftField.blockSortOrder - rightField.blockSortOrder;
      }
      const blockNameComparison = String(
        leftField.blockName || "",
      ).localeCompare(String(rightField.blockName || ""));
      if (blockNameComparison !== 0) {
        return blockNameComparison;
      }
      if (leftField.fieldSortOrder !== rightField.fieldSortOrder) {
        return leftField.fieldSortOrder - rightField.fieldSortOrder;
      }
      return (leftField.sortOrder || 0) - (rightField.sortOrder || 0);
    });

  const normalizeAdditionalFieldsForSubmit = (fields) => {
    const source = normalizeAdditionalFieldsForDisplay(fields);
    const sortedSource = sortAdditionalFieldEntries(
      source.map((field, index) => ({ field, fieldIndex: index })),
    ).map(({ field }) => field);
    return sortedSource.map((field, index) => {
      const resolved = resolveFieldMetadata(field, {
        blockSortOrder: field.blockSortOrder || 1,
        fieldSortOrder: field.fieldSortOrder || index + 1,
      });
      return {
        ...field,
        sortOrder: index + 1,
        fieldSortOrder: resolved.fieldSortOrder,
        blockSortOrder: resolved.blockSortOrder,
        blockName: resolved.blockName,
        entryScope: resolved.entryScope,
        includeInValidation: resolved.includeInValidation,
        metadataJson: buildFieldMetadataJson({ ...field, ...resolved }),
      };
    });
  };

  const resultLayoutField = (values) => {
    if (values.resultActive === false) return null;
    const blockName =
      values.resultBlockName ||
      resolveDefaultBlockName(values.resultEntryScope);
    const sibling = normalizeAdditionalFieldsForDisplay(
      values.additionalFields,
    ).find((field) => field.active !== false && field.blockName === blockName);
    return {
      blockName,
      blockSortOrder:
        sibling?.blockSortOrder || values.resultBlockSortOrder || 1,
      fieldSortOrder: values.resultFieldSortOrder || 1,
      entryScope: values.resultEntryScope || "OFFICIAL",
    };
  };

  const applyPendingBlocks = (values) =>
    Object.entries(pendingBlockNames).reduce(
      (fields, [index, name]) =>
        assignAdditionalFieldBlock(
          fields,
          Number(index),
          name,
          resultLayoutField(values),
        ),
      normalizeAdditionalFieldsForDisplay(values.additionalFields),
    );

  const handleSubmit = (values) => {
    const additionalFields = normalizeAdditionalFieldsForSubmit(
      applyPendingBlocks(values),
    );
    const result = resultLayoutField({ ...values, additionalFields });
    const nextValues = {
      ...values,
      // The API requires a type ID even when the primary result is inactive.
      resultType:
        values.resultActive === false &&
        (!values.resultType || values.resultType === "0")
          ? String(
              resultTypeCodes.find((item) => item.value === "R")?.id ||
                values.resultType ||
                "",
            )
          : values.resultType,
      additionalFields,
      resultBlockSortOrder:
        result?.blockSortOrder || values.resultBlockSortOrder,
    };
    handleNextStep(
      {
        ...nextValues,
        resultDisplayConfigJson: buildResultDisplayConfigJson(nextValues),
      },
      true,
    );
  };

  return (
    <>
      <Formik
        initialValues={formData}
        validationSchema={Yup.object({
          resultType: Yup.string().when("resultActive", {
            is: (resultActive) => resultActive !== false,
            then: (schema) =>
              schema
                .notOneOf(
                  ["0", ""],
                  intl.formatMessage({
                    id: "test.resultType.required",
                    defaultMessage: "Result Type is required",
                  }),
                )
                .required(
                  intl.formatMessage({
                    id: "test.resultType.required",
                    defaultMessage: "Result Type is required",
                  }),
                ),
            otherwise: (schema) => schema.notRequired(),
          }),
          additionalFields: Yup.array()
            // Validate the destination even when Next is used before field-level OK.
            .transform((fields) =>
              Array.isArray(fields)
                ? fields.map((field, index) => ({
                    ...field,
                    blockName: pendingBlockNames[index] || field.blockName,
                  }))
                : fields,
            )
            .of(
              Yup.object().shape({
                displayName: Yup.string()
                  .trim()
                  .when("active", {
                    is: (active) => active !== false,
                    then: (schema) =>
                      schema.required("Display Name is required"),
                    otherwise: (schema) => schema.notRequired(),
                  }),
                fieldType: Yup.string().when("active", {
                  is: (active) => active !== false,
                  then: (schema) => schema.required("Field Type is required"),
                  otherwise: (schema) => schema.notRequired(),
                }),
                blockName: Yup.string()
                  .trim()
                  .when("active", {
                    is: (active) => active !== false,
                    then: (schema) => schema.required("Block is required"),
                    otherwise: (schema) => schema.notRequired(),
                  }),
                entryScope: Yup.string().when("active", {
                  is: (active) => active !== false,
                  then: (schema) =>
                    schema
                      .oneOf(["OFFICIAL", "PRELIMINARY"])
                      .required("Entry Scope is required"),
                  otherwise: (schema) => schema.notRequired(),
                }),
                options: Yup.array().when(["fieldType", "active"], {
                  is: (fieldType, active) =>
                    optionBasedTypes.has(fieldType) && active !== false,
                  then: (schema) =>
                    schema
                      .of(
                        Yup.object().shape({
                          optionLabel: Yup.string()
                            .trim()
                            .required("Option Label is required"),
                        }),
                      )
                      .min(1, "At least one option is required"),
                  otherwise: (schema) => schema.notRequired(),
                }),
              }),
            )
            .test(
              "valid-result-conditions",
              intl.formatMessage({
                id: "test.additionalFields.conditions.invalid",
              }),
              function (fields = []) {
                const active = fields.filter((field) => field.active !== false);
                const keys = new Set(
                  active
                    .filter((field) => field.fieldType !== "DOCUMENT")
                    .map(normalizeAdditionalFieldKey),
                );
                for (let index = 0; index < fields.length; index++) {
                  const field = fields[index];
                  const metadata = parseFieldMetadata(field.metadataJson);
                  if (field.active === false || !metadata.rules) continue;
                  try {
                    const allowed = new Set(keys);
                    allowed.delete(normalizeAdditionalFieldKey(field));
                    if (!rulesToMetadata(rulesFromMetadata(metadata), allowed))
                      throw new Error();
                  } catch (_error) {
                    return this.createError({
                      path: `additionalFields[${index}].metadataJson`,
                      message: intl.formatMessage({
                        id: "test.additionalFields.conditions.invalid",
                      }),
                    });
                  }
                }
                return true;
              },
            )
            .test(
              "unique-normalized-field-key",
              "Additional field key must be unique",
              function (fields) {
                if (!Array.isArray(fields)) {
                  return true;
                }
                const seen = new Set();
                for (let i = 0; i < fields.length; i++) {
                  const normalizedKey = normalizeAdditionalFieldKey(fields[i]);
                  if (!normalizedKey) {
                    continue;
                  }
                  if (seen.has(normalizedKey)) {
                    return this.createError({
                      path: `additionalFields[${i}].fieldKey`,
                      message: "Additional field key must be unique",
                    });
                  }
                  seen.add(normalizedKey);
                }
                return true;
              },
            )
            .test(
              "single-tube-selector",
              "Only one tube selector field can be configured per test",
              function (fields) {
                const parentValues = this.parent || {};
                const enabledSelectors = fields.filter(
                  (field) =>
                    field?.active !== false &&
                    String(field?.fieldType || "").toUpperCase() === "NUMBER" &&
                    field?.tubeSelectorEnabled === true,
                );
                const selectorCount =
                  enabledSelectors.length +
                  (parentValues?.resultActive !== false &&
                  parentValues?.resultTubeSelectorEnabled === true
                    ? 1
                    : 0);
                if (selectorCount > 1) {
                  return this.createError({
                    path: "resultTubeSelectorEnabled",
                    message:
                      "Only one tube selector field can be configured per test",
                  });
                }
                return true;
              },
            )
            .test(
              "single-tube-quantity-source-per-block",
              "Only one tube quantity source field is allowed per block",
              function (fields) {
                const sourceCountByBlock = new Map();
                const parentValues = this.parent || {};
                const resultTypeCode = resolveResultTypeCode(
                  parentValues?.resultType,
                );
                if (
                  parentValues?.resultActive !== false &&
                  resultTypeCode === "N" &&
                  parentValues?.resultTubeQuantitySource === true
                ) {
                  const resultBlockKey = String(
                    parentValues?.resultBlockName || "",
                  ).trim();
                  if (resultBlockKey) {
                    sourceCountByBlock.set(resultBlockKey, 1);
                  }
                }
                if (!Array.isArray(fields)) {
                  return true;
                }
                for (let i = 0; i < fields.length; i++) {
                  const field = fields[i];
                  if (
                    field?.active === false ||
                    field?.tubeQuantitySource !== true ||
                    String(field?.fieldType || "").toUpperCase() !== "NUMBER"
                  ) {
                    continue;
                  }
                  const blockKey = String(field?.blockName || "").trim();
                  if (!blockKey) {
                    continue;
                  }
                  const nextCount = (sourceCountByBlock.get(blockKey) || 0) + 1;
                  sourceCountByBlock.set(blockKey, nextCount);
                  if (nextCount > 1) {
                    return this.createError({
                      path: `additionalFields[${i}].tubeQuantitySource`,
                      message:
                        "Only one tube quantity source field is allowed per block",
                    });
                  }
                }
                return true;
              },
            ),
          // loinc: Yup.string().matches(
          //   /^(?!-)(?:\d+-)*\d+$/,
          //   "Loinc must contain only numbers",
          // ),
          // .required("Loinc is required"),
          orderable: Yup.string().oneOf(["Y", "N"], "Orderable must be Y or N"),
          directSampleUsageEnabled: Yup.string().oneOf(
            ["Y", "N"],
            "Direct sample usage must be Y or N",
          ),
          allowProcessingInAlternateFlow: Yup.string().oneOf(["Y", "N"]),
          skipValidationWhenParentComplete: Yup.string().oneOf(
            ["Y", "N"],
            "Skip validation when parent complete must be Y or N",
          ),
          notifyResults: Yup.string().oneOf(
            ["Y", "N"],
            "Notify Results must be Y or N",
          ),
          inLabOnly: Yup.string().oneOf(
            ["Y", "N"],
            "In Lab Only must be Y or N",
          ),
          antimicrobialResistance: Yup.string().oneOf(
            ["Y", "N"],
            "Antimicrobial Resistance must be Y or N",
          ),
          active: Yup.string().oneOf(["Y", "N"], "Active must be Y or N"),
        })}
        enableReinitialize={true}
        validateOnChange={true}
        validateOnBlur={true}
        onSubmit={(values, actions) => {
          handleSubmit(values);
          actions.setSubmitting(false);
        }}
      >
        {({
          values,
          handleChange,
          handleBlur,
          touched,
          errors,
          setFieldValue,
          setValues,
          validateForm,
          setTouched,
          submitForm,
        }) => {
          const triggerValidationFeedback = async () => {
            const validationErrors = await validateForm();
            if (Object.keys(validationErrors || {}).length === 0) {
              submitForm();
              return;
            }
            setTouched(buildTouchedShape(values), true);
            const firstError = collectErrorMessages(validationErrors)[0];
            addNotification({
              title: intl.formatMessage({ id: "notification.title" }),
              message:
                firstError ||
                intl.formatMessage({
                  id: "validation.field.required",
                  defaultMessage: "This field is required",
                }),
              kind: NotificationKinds.error,
            });
            setNotificationVisible(true);
          };

          const handelResultType = (e) => {
            const selectedId = e.target.value;
            const idToCode = Object.fromEntries(
              resultTypeCodes.map((item) => [String(item.id), item.value]),
            );
            const selectedResultTypeObject = resultTypeList.find(
              (item) => String(item.id) === String(selectedId),
            );

            setFieldValue("resultType", String(selectedId));

            if (selectedResultTypeObject) {
              setSelectedResultTypeList({
                ...selectedResultTypeObject,
                code: idToCode[String(selectedId)],
              });
            }
          };

          const handleAntimicrobialResistance = (e) => {
            setFieldValue(
              "antimicrobialResistance",
              e.target.checked ? "Y" : "N",
            );
          };
          const handleIsActive = (e) => {
            setFieldValue("active", e.target.checked ? "Y" : "N");
          };
          const handleOrderable = (e) => {
            setFieldValue("orderable", e.target.checked ? "Y" : "N");
          };
          const handleDirectSampleUsage = (e) => {
            setFieldValue(
              "directSampleUsageEnabled",
              e.target.checked ? "Y" : "N",
            );
          };
          const handleSkipValidationWhenParentComplete = (e) => {
            setFieldValue(
              "skipValidationWhenParentComplete",
              e.target.checked ? "Y" : "N",
            );
          };
          const normalizedAdditionalFields =
            normalizeAdditionalFieldsForDisplay(values.additionalFields);
          // The primary result is a layout-only entry; never include it in additionalFields payloads.
          const primaryFieldIndex = normalizedAdditionalFields.length;
          const primaryField = resultLayoutField(values);
          const layoutFields = primaryField
            ? [
                ...normalizedAdditionalFields,
                {
                  ...primaryField,
                  displayName:
                    values.resultName ||
                    intl.formatMessage({
                      id: "test.resultFields.primaryResult",
                    }),
                },
              ]
            : normalizedAdditionalFields;
          const isUnplacedField = (fieldIndex, field) =>
            fieldIndex !== primaryFieldIndex &&
            !field?.id &&
            !confirmedAdditionalFieldIndexes.includes(fieldIndex);
          const activeEntries = layoutFields
            .map((field, fieldIndex) => ({ field, fieldIndex }))
            .filter(({ field }) => field?.active !== false);
          const activeAdditionalFields = [
            ...sortAdditionalFieldEntries(
              activeEntries.filter(
                ({ field, fieldIndex }) => !isUnplacedField(fieldIndex, field),
              ),
            ),
            ...activeEntries.filter(({ field, fieldIndex }) =>
              isUnplacedField(fieldIndex, field),
            ),
          ];
          const hasUnplacedFields = activeEntries.some(
            ({ field, fieldIndex }) => isUnplacedField(fieldIndex, field),
          );
          const orderedBlocks = getAdditionalBlocks(layoutFields);
          const blockOptions = [
            ...new Set([
              ...getAdditionalBlocks(
                normalizedAdditionalFields,
                resultLayoutField(values),
              ).map(({ name }) => name),
              ...Object.values(pendingBlockNames),
            ]),
          ];
          const persistLayout = (fields) => {
            const nextPrimary = fields[primaryFieldIndex];
            setValues((current) => ({
              ...current,
              additionalFields: fields
                .slice(0, primaryFieldIndex)
                .map((field) => ({
                  ...field,
                  metadataJson: buildFieldMetadataJson(field),
                })),
              ...(nextPrimary
                ? {
                    resultBlockName: nextPrimary.blockName,
                    resultBlockSortOrder: nextPrimary.blockSortOrder,
                    resultFieldSortOrder: nextPrimary.fieldSortOrder,
                  }
                : {}),
            }));
          };
          const handleMoveBlock = (blockName, direction) =>
            persistLayout(
              moveAdditionalBlock(layoutFields, blockName, direction),
            );
          const handleMoveField = (fieldIndex, direction) =>
            persistLayout(
              moveAdditionalField(layoutFields, fieldIndex, direction),
            );
          const handleResultBlockChange = (name) =>
            persistLayout(
              assignAdditionalFieldBlock(layoutFields, primaryFieldIndex, name),
            );
          const clearPendingBlock = (fieldIndex) =>
            setPendingBlockNames((previous) => {
              const next = { ...previous };
              delete next[fieldIndex];
              return next;
            });
          const firstDraftAdditionalFieldIndex =
            activeAdditionalFields.findIndex(({ field, fieldIndex }) =>
              isUnplacedField(fieldIndex, field),
            );
          const inactiveAdditionalFields = normalizedAdditionalFields
            .map((field, index) => ({ field, fieldIndex: index }))
            .filter(({ field }) => field?.active === false);
          const isResultFieldActive = values.resultActive !== false;

          const handleAddAdditionalField = () => {
            const lastVisibleEntry =
              activeAdditionalFields[activeAdditionalFields.length - 1];
            const lastVisibleField = lastVisibleEntry?.field || {};
            const lastVisibleBlockName =
              lastVisibleField?.blockName || defaultOfficialBlock;
            const lastVisibleEntryScope =
              lastVisibleField?.entryScope || "OFFICIAL";
            const lastVisibleBlockSortOrder =
              lastVisibleField?.blockSortOrder || 1;
            const lastFieldSortOrderInBlock = activeAdditionalFields
              .filter(
                ({ field }) =>
                  String(field?.blockName || "").trim() ===
                  String(lastVisibleBlockName || "").trim(),
              )
              .reduce(
                (highest, { field }) =>
                  Math.max(highest, Number(field?.fieldSortOrder) || 0),
                0,
              );
            const nextFields = [
              ...normalizedAdditionalFields,
              {
                fieldKey: "",
                displayName: "",
                fieldType: "TEXT",
                required: false,
                active: true,
                sortOrder: normalizedAdditionalFields.length + 1,
                fieldSortOrder: lastFieldSortOrderInBlock + 1,
                blockSortOrder: lastVisibleBlockSortOrder,
                defaultValue: "",
                maxLength: "",
                metadataJson: JSON.stringify({
                  resultBlock: lastVisibleBlockName,
                  entryScope: lastVisibleEntryScope,
                  includeInValidation: true,
                  blockSortOrder: lastVisibleBlockSortOrder,
                  fieldSortOrder: lastFieldSortOrderInBlock + 1,
                }),
                blockName: lastVisibleBlockName,
                entryScope: lastVisibleEntryScope,
                includeInValidation: true,
                documentAccept: "",
                documentMaxSizeMb: "",
                tubeSelectorEnabled: false,
                tubeSelectorMin: "1",
                tubeSelectorMax: "2",
                tubeActivationCount: "",
                tubeQuantitySource: false,
                tubeLabelEnabled: false,
                childTubeUsageBlockEnabled: false,
                options: [],
              },
            ];
            setFieldValue("additionalFields", nextFields);
            setEditingAdditionalFieldIndexes((previous) =>
              Array.from(new Set([...previous, nextFields.length - 1])),
            );
            setTimeout(() => {
              additionalFieldsEndRef.current?.scrollIntoView({
                behavior: "smooth",
                block: "end",
              });
            }, 0);
          };

          const handleDisableAdditionalField = (fieldIndex) => {
            clearPendingBlock(fieldIndex);
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            target.active = false;
            target.metadataJson = buildFieldMetadataJson(target);
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
            setEditingAdditionalFieldIndexes((previous) =>
              previous.filter((index) => index !== fieldIndex),
            );
          };

          const handleEnableAdditionalField = (fieldIndex) => {
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            target.active = true;
            target.metadataJson = buildFieldMetadataJson(target);
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
          };

          const handleStartEditAdditionalField = (fieldIndex) => {
            setEditingAdditionalFieldIndexes((previous) =>
              Array.from(new Set([...previous, fieldIndex])),
            );
          };

          const handleStopEditAdditionalField = (fieldIndex) => {
            if (pendingBlockNames[fieldIndex]) {
              persistLayout(
                assignAdditionalFieldBlock(
                  normalizedAdditionalFields,
                  fieldIndex,
                  pendingBlockNames[fieldIndex],
                  resultLayoutField(values),
                ),
              );
            }
            clearPendingBlock(fieldIndex);
            setConfirmedAdditionalFieldIndexes((previous) => [
              ...new Set([...previous, fieldIndex]),
            ]);
            setEditingAdditionalFieldIndexes((previous) =>
              previous.filter((index) => index !== fieldIndex),
            );
          };

          const handleAdditionalFieldChange = (fieldIndex, key, newValue) => {
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            target[key] = newValue;
            if (key === "entryScope") {
              const normalizedScope = sanitizeEntryScope(newValue);
              target.entryScope = normalizedScope;
              if (
                !target.blockName ||
                (typeof target.blockName === "string" &&
                  target.blockName.trim().length === 0)
              ) {
                target.blockName = resolveDefaultBlockName(normalizedScope);
              }
              if (normalizedScope === "PRELIMINARY") {
                target.includeInValidation = false;
              } else if (target.includeInValidation == null) {
                target.includeInValidation = true;
              }
            }
            if (key === "fieldType" && !optionBasedTypes.has(newValue)) {
              target.options = [];
            }
            if (
              key === "fieldType" &&
              String(newValue || "").toUpperCase() !== "USER"
            ) {
              target.userProfileCodes = [];
              target.userDisplayMode = USER_DISPLAY_MODE_BOTH;
            } else if (
              key === "fieldType" &&
              String(newValue || "").toUpperCase() === "USER" &&
              !target.userDisplayMode
            ) {
              target.userDisplayMode = USER_DISPLAY_MODE_BOTH;
            }
            if (
              key === "fieldType" &&
              String(newValue || "").toUpperCase() !== "NUMBER"
            ) {
              target.tubeSelectorEnabled = false;
              target.tubeQuantitySource = false;
            }
            if (
              key === "fieldType" &&
              String(newValue || "").toUpperCase() !== "DOCUMENT"
            ) {
              target.documentAccept = "";
              target.documentMaxSizeMb = "";
            }
            const resolved = resolveFieldMetadata(target);
            target.blockName = resolved.blockName;
            target.entryScope = resolved.entryScope;
            target.includeInValidation = resolved.includeInValidation;
            target.blockSortOrder = resolved.blockSortOrder;
            target.fieldSortOrder = resolved.fieldSortOrder;
            if (key === "blockSortOrder") {
              const siblingBlockKey = String(target.blockName || "").trim();
              nextFields.forEach((field, index) => {
                if (index === fieldIndex) {
                  return;
                }
                const siblingResolved = resolveFieldMetadata(field);
                const currentBlockKey = String(
                  siblingResolved.blockName || "",
                ).trim();
                if (currentBlockKey !== siblingBlockKey) {
                  return;
                }
                nextFields[index] = {
                  ...field,
                  blockSortOrder: resolved.blockSortOrder,
                  metadataJson: buildFieldMetadataJson({
                    ...field,
                    ...siblingResolved,
                    blockSortOrder: resolved.blockSortOrder,
                  }),
                };
              });
            }
            if (key === "tubeActivationCount") {
              const siblingBlockKey = String(target.blockName || "").trim();
              nextFields.forEach((field, index) => {
                if (index === fieldIndex) {
                  return;
                }
                const siblingResolved = resolveFieldMetadata(field);
                const currentBlockKey = String(
                  siblingResolved.blockName || "",
                ).trim();
                if (currentBlockKey !== siblingBlockKey) {
                  return;
                }
                nextFields[index] = {
                  ...field,
                  tubeActivationCount: String(newValue || "").trim(),
                  metadataJson: buildFieldMetadataJson({
                    ...field,
                    ...siblingResolved,
                    tubeActivationCount: String(newValue || "").trim(),
                  }),
                };
              });
            }
            if (key === "childTubeUsageBlockEnabled") {
              const siblingBlockKey = String(target.blockName || "").trim();
              nextFields.forEach((field, index) => {
                if (index === fieldIndex) {
                  return;
                }
                const siblingResolved = resolveFieldMetadata(field);
                const currentBlockKey = String(
                  siblingResolved.blockName || "",
                ).trim();
                if (currentBlockKey !== siblingBlockKey) {
                  return;
                }
                nextFields[index] = {
                  ...field,
                  childTubeUsageBlockEnabled: newValue === true,
                  metadataJson: buildFieldMetadataJson({
                    ...field,
                    ...siblingResolved,
                    childTubeUsageBlockEnabled: newValue === true,
                  }),
                };
              });
            }
            if (key === "tubeLabelEnabled") {
              const siblingBlockKey = String(target.blockName || "").trim();
              nextFields.forEach((field, index) => {
                if (index === fieldIndex) {
                  return;
                }
                const siblingResolved = resolveFieldMetadata(field);
                const currentBlockKey = String(
                  siblingResolved.blockName || "",
                ).trim();
                if (currentBlockKey !== siblingBlockKey) {
                  return;
                }
                nextFields[index] = {
                  ...field,
                  tubeLabelEnabled: newValue === true,
                  metadataJson: buildFieldMetadataJson({
                    ...field,
                    ...siblingResolved,
                    tubeLabelEnabled: newValue === true,
                  }),
                };
              });
            }
            if (key === "blockName" || key === "entryScope") {
              const siblingBlockKey = String(target.blockName || "").trim();
              const matchingField = nextFields.find((field, index) => {
                if (index === fieldIndex) {
                  return false;
                }
                const siblingResolved = resolveFieldMetadata(field);
                return (
                  String(siblingResolved.blockName || "").trim() ===
                  siblingBlockKey
                );
              });
              if (matchingField) {
                target.blockSortOrder =
                  resolveFieldMetadata(matchingField).blockSortOrder;
              }
            }
            target.metadataJson = buildFieldMetadataJson(target);
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
          };

          const isFieldEditable = (fieldIndex, field) =>
            isUnplacedField(fieldIndex, field) ||
            editingAdditionalFieldIndexes.includes(fieldIndex);

          const handleAddFieldOption = (fieldIndex) => {
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            const options = Array.isArray(target.options) ? target.options : [];
            target.options = [
              ...options,
              createEmptyOption(options.length + 1),
            ];
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
          };

          const handleRemoveFieldOption = (fieldIndex, optionIndex) => {
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            if (
              target.hasSavedValues === true &&
              target.options?.[optionIndex]?.id != null
            ) {
              return;
            }
            const options = Array.isArray(target.options) ? target.options : [];
            target.options = options
              .filter((_, index) => index !== optionIndex)
              .map((option, index) => ({ ...option, sortOrder: index + 1 }));
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
          };

          const handleFieldOptionChange = (
            fieldIndex,
            optionIndex,
            key,
            newValue,
          ) => {
            const nextFields = [...normalizedAdditionalFields];
            const target = { ...(nextFields[fieldIndex] || {}) };
            if (
              target.hasSavedValues === true &&
              target.options?.[optionIndex]?.id != null &&
              key !== "active"
            ) {
              return;
            }
            const options = Array.isArray(target.options)
              ? [...target.options]
              : [];
            const option = { ...(options[optionIndex] || {}) };
            option[key] = newValue;
            if (key === "optionLabel" && option.isAutoGeneratedKey) {
              option.optionKey = toCodeCandidate(newValue);
            }
            options[optionIndex] = option;
            target.options = options;
            nextFields[fieldIndex] = target;
            setFieldValue("additionalFields", nextFields);
          };

          return (
            <Form>
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <div style={{ marginBottom: "0.75rem" }}>
                    <Checkbox
                      id="result-active"
                      labelText={intl.formatMessage({
                        id: "label.active",
                        defaultMessage: "Active",
                      })}
                      checked={isResultFieldActive}
                      onChange={(event) =>
                        setFieldValue("resultActive", event.target.checked)
                      }
                    />
                  </div>
                  <div>
                    <>
                      <FormattedMessage id="field.resultType" />
                      {isResultFieldActive && (
                        <span style={{ color: "red" }}>*</span>
                      )}
                    </>
                    <br />
                    <Select
                      onBlur={handleBlur}
                      id={`select-result-type`}
                      name="resultType"
                      hideLabel
                      required={isResultFieldActive}
                      disabled={!isResultFieldActive}
                      onChange={(e) => {
                        handelResultType(e);
                      }}
                      value={values.resultType}
                      invalid={
                        isResultFieldActive &&
                        touched.resultType &&
                        !!errors.resultType
                      }
                      invalidText={touched.resultType && errors.resultType}
                    >
                      <SelectItem
                        value="0"
                        text={intl.formatMessage({
                          id: "input.placeholder.selectResultType",
                          defaultMessage: "Select Result Type",
                        })}
                      />
                      {resultTypeList?.map((test) => (
                        <SelectItem
                          key={test.id}
                          value={String(test.id)}
                          text={intl.formatMessage({
                            id: `test.resultType.option.${resolveResultTypeCode(test.id)}`,
                            defaultMessage: test.value,
                          })}
                        />
                      ))}
                    </Select>
                  </div>
                  <br />
                  <div>
                    <FormattedMessage id="label.loinc" />
                    <br />
                    <TextInput
                      disabled={!isResultFieldActive}
                      labelText=""
                      id="loinc"
                      name="loinc"
                      value={values.loinc}
                      placeholder={intl.formatMessage({
                        id: "label.example.loinc",
                        defaultMessage: "Example: 430-0, 43166-0, 43167-8",
                      })}
                      onChange={(e) => {
                        handleChange(e);
                      }}
                      invalid={touched.loinc && !!errors.loinc}
                      invalidText={touched.loinc && errors.loinc}
                    />
                  </div>
                  <br />
                  <div>
                    <FormattedMessage id="field.resultName" />
                    <br />
                    <TextInput
                      disabled={!isResultFieldActive}
                      labelText=""
                      id="resultName"
                      name="resultName"
                      value={values.resultName}
                      onChange={(e) => {
                        handleChange(e);
                      }}
                      invalid={touched.resultName && !!errors.resultName}
                      invalidText={touched.resultName && errors.resultName}
                    />
                  </div>
                  <>
                    <>
                      <div>
                        <Grid
                          fullWidth
                          className="test-additional-fields__primary-settings"
                        >
                          <Column lg={8} md={4} sm={4}>
                            <AdditionalFieldBlockSelector
                              disabled={!isResultFieldActive}
                              id="result-block-name"
                              value={
                                values.resultBlockName ||
                                resolveDefaultBlockName(values.resultEntryScope)
                              }
                              blocks={blockOptions}
                              onChange={handleResultBlockChange}
                            />
                          </Column>
                          <Column lg={4} md={4} sm={4}>
                            <Select
                              disabled={!isResultFieldActive}
                              id="result-entry-scope"
                              name="resultEntryScope"
                              labelText={intl.formatMessage({
                                id: "test.additionalFields.entryScope",
                                defaultMessage: "Entry Scope",
                              })}
                              value={values.resultEntryScope || "OFFICIAL"}
                              onChange={handleChange}
                            >
                              {entryScopeOptions.map((scopeOption) => (
                                <SelectItem
                                  key={`result-scope-${scopeOption}`}
                                  value={scopeOption}
                                  text={intl.formatMessage({
                                    id:
                                      scopeOption === "OFFICIAL"
                                        ? "test.additionalFields.entryScope.official"
                                        : "test.additionalFields.entryScope.preliminary",
                                  })}
                                />
                              ))}
                            </Select>
                          </Column>

                          <Column lg={4} md={4} sm={4}>
                            <TextInput
                              disabled={!isResultFieldActive}
                              id="result-tube-activation-count"
                              name="resultTubeActivationCount"
                              type="number"
                              min="1"
                              labelText={intl.formatMessage({
                                id: "test.additionalFields.tubeActivationCount",
                              })}
                              value={values.resultTubeActivationCount || ""}
                              onChange={handleChange}
                            />
                          </Column>
                        </Grid>
                        {resolveResultTypeCode(values.resultType) === "N" && (
                          <>
                            <div
                              style={{
                                display: "flex",
                                gap: "1rem",
                                alignItems: "center",
                                marginTop: "0.75rem",
                                flexWrap: "wrap",
                              }}
                            >
                              <Checkbox
                                disabled={!isResultFieldActive}
                                id="result-tube-selector-enabled"
                                labelText={intl.formatMessage({
                                  id: "test.additionalFields.tubeSelector",
                                })}
                                checked={
                                  values.resultTubeSelectorEnabled === true
                                }
                                onChange={(event) =>
                                  setFieldValue(
                                    "resultTubeSelectorEnabled",
                                    event.target.checked,
                                  )
                                }
                              />
                              <Checkbox
                                disabled={!isResultFieldActive}
                                id="result-tube-quantity-source"
                                labelText={intl.formatMessage({
                                  id: "test.additionalFields.tubeQuantitySource",
                                })}
                                checked={
                                  values.resultTubeQuantitySource === true
                                }
                                onChange={(event) =>
                                  setFieldValue(
                                    "resultTubeQuantitySource",
                                    event.target.checked,
                                  )
                                }
                              />
                              <Checkbox
                                disabled={!isResultFieldActive}
                                id="result-tube-label-enabled"
                                labelText={intl.formatMessage({
                                  id: "test.additionalFields.tubeLabel",
                                  defaultMessage: "Generate tube label",
                                })}
                                checked={values.resultTubeLabelEnabled === true}
                                onChange={(event) =>
                                  setFieldValue(
                                    "resultTubeLabelEnabled",
                                    event.target.checked,
                                  )
                                }
                              />
                              <Checkbox
                                disabled={!isResultFieldActive}
                                id="result-child-tube-usage-block-enabled"
                                labelText={intl.formatMessage({
                                  id: "test.additionalFields.childTubeUsageBlock",
                                  defaultMessage:
                                    "Participates in child tube usage",
                                })}
                                checked={
                                  values.resultChildTubeUsageBlockEnabled ===
                                  true
                                }
                                onChange={(event) =>
                                  setFieldValue(
                                    "resultChildTubeUsageBlockEnabled",
                                    event.target.checked,
                                  )
                                }
                              />
                            </div>
                            {values.resultTubeSelectorEnabled === true && (
                              <Grid
                                condensed
                                fullWidth
                                style={{ marginTop: "0.75rem" }}
                              >
                                <Column lg={4} md={4} sm={4}>
                                  <TextInput
                                    disabled={!isResultFieldActive}
                                    id="result-tube-selector-min"
                                    name="resultTubeSelectorMin"
                                    type="number"
                                    min="1"
                                    labelText={intl.formatMessage({
                                      id: "test.additionalFields.tubeSelectorMin",
                                    })}
                                    value={values.resultTubeSelectorMin || "1"}
                                    onChange={handleChange}
                                  />
                                </Column>
                                <Column lg={4} md={4} sm={4}>
                                  <TextInput
                                    disabled={!isResultFieldActive}
                                    id="result-tube-selector-max"
                                    name="resultTubeSelectorMax"
                                    type="number"
                                    min="1"
                                    labelText={intl.formatMessage({
                                      id: "test.additionalFields.tubeSelectorMax",
                                    })}
                                    value={values.resultTubeSelectorMax || "2"}
                                    onChange={handleChange}
                                  />
                                </Column>
                              </Grid>
                            )}
                          </>
                        )}
                      </div>
                    </>
                  </>
                  <br />
                  <div className="test-additional-fields">
                    <Heading className="test-additional-fields__title">
                      <FormattedMessage
                        id={
                          isResultFieldActive
                            ? "test.resultFields.title"
                            : "test.additionalFields.title"
                        }
                      />
                    </Heading>
                    <p className="test-additional-fields__description">
                      <FormattedMessage
                        id={
                          isResultFieldActive
                            ? "test.resultFields.description"
                            : "test.additionalFields.description"
                        }
                      />
                    </p>
                    {activeAdditionalFields.map(
                      ({ field, fieldIndex }, groupIndex) => {
                        const isPrimary = fieldIndex === primaryFieldIndex;
                        const isDraftField = isUnplacedField(fieldIndex, field);
                        const blockPosition = orderedBlocks.findIndex(
                          ({ name }) => name === field.blockName,
                        );
                        const siblings = getAdditionalFieldSiblings(
                          layoutFields,
                          fieldIndex,
                        );
                        const fieldPosition = siblings.findIndex(
                          ({ index }) => index === fieldIndex,
                        );
                        const pendingMove =
                          pendingBlockNames[fieldIndex] &&
                          pendingBlockNames[fieldIndex] !== field.blockName;
                        const fieldType = field?.fieldType || "TEXT";
                        const supportsOptions = optionBasedTypes.has(fieldType);
                        const isEditable = isFieldEditable(fieldIndex, field);
                        const structureLockedByData =
                          field?.hasSavedValues === true;
                        const blockName =
                          field?.blockName || defaultOfficialBlock || "-";
                        const previousBlockName = isDraftField
                          ? null
                          : activeAdditionalFields[groupIndex - 1]?.field
                              ?.blockName ||
                            defaultOfficialBlock ||
                            "-";
                        const isFirstFieldInBlock =
                          !isDraftField &&
                          (groupIndex === 0 || previousBlockName !== blockName);
                        const entryScopeLabel = intl.formatMessage({
                          id:
                            field?.entryScope === "PRELIMINARY"
                              ? "test.additionalFields.entryScope.preliminary"
                              : "test.additionalFields.entryScope.official",
                          defaultMessage:
                            field?.entryScope === "PRELIMINARY"
                              ? "Preliminary"
                              : "Official",
                        });
                        return (
                          <div
                            key={
                              isPrimary
                                ? "primary-result"
                                : `additional-field-grouped-${fieldIndex}`
                            }
                            className="test-additional-fields__item"
                          >
                            {isDraftField &&
                              groupIndex === firstDraftAdditionalFieldIndex && (
                                <div className="test-additional-fields__draft-divider" />
                              )}
                            {isFirstFieldInBlock && (
                              <Grid
                                fullWidth
                                className="test-additional-fields__block"
                              >
                                <Column lg={12} md={6} sm={2}>
                                  <p className="test-additional-fields__eyebrow">
                                    <FormattedMessage id="test.additionalFields.blockName" />
                                  </p>
                                  <Heading className="test-additional-fields__block-title">
                                    {blockName}
                                  </Heading>
                                </Column>
                                <Column
                                  lg={4}
                                  md={2}
                                  sm={2}
                                  className="test-additional-fields__count"
                                >
                                  <Tag type="cool-gray">
                                    {intl.formatMessage(
                                      {
                                        id: "test.additionalFields.group.count",
                                      },
                                      {
                                        count: activeAdditionalFields.filter(
                                          ({
                                            field: siblingField,
                                            fieldIndex: siblingIndex,
                                          }) =>
                                            !isUnplacedField(
                                              siblingIndex,
                                              siblingField,
                                            ) &&
                                            (siblingField?.blockName ||
                                              defaultOfficialBlock ||
                                              "-") === blockName,
                                        ).length,
                                      },
                                    )}
                                  </Tag>
                                  <div className="test-additional-fields__reorder">
                                    <Button
                                      type="button"
                                      kind="ghost"
                                      size="sm"
                                      hasIconOnly
                                      renderIcon={ArrowUp}
                                      iconDescription={intl.formatMessage(
                                        {
                                          id: "test.additionalFields.moveBlockUp",
                                        },
                                        { name: blockName },
                                      )}
                                      disabled={
                                        hasUnplacedFields || blockPosition <= 0
                                      }
                                      onClick={() =>
                                        handleMoveBlock(blockName, -1)
                                      }
                                    />
                                    <Button
                                      type="button"
                                      kind="ghost"
                                      size="sm"
                                      hasIconOnly
                                      renderIcon={ArrowDown}
                                      iconDescription={intl.formatMessage(
                                        {
                                          id: "test.additionalFields.moveBlockDown",
                                        },
                                        { name: blockName },
                                      )}
                                      disabled={
                                        hasUnplacedFields ||
                                        blockPosition >=
                                          orderedBlocks.length - 1
                                      }
                                      onClick={() =>
                                        handleMoveBlock(blockName, 1)
                                      }
                                    />
                                  </div>
                                </Column>
                              </Grid>
                            )}
                            {isPrimary ? (
                              <Section
                                className="test-additional-fields__card test-additional-fields__primary-row"
                                aria-labelledby="primary-result-heading"
                              >
                                <Grid
                                  fullWidth
                                  className="test-additional-fields__card-header"
                                >
                                  <Column lg={12} md={6} sm={2}>
                                    <Heading
                                      id="primary-result-heading"
                                      className="test-additional-fields__primary-title"
                                    >
                                      {field.displayName}
                                    </Heading>
                                    <div className="test-additional-fields__tags">
                                      <Tag type="gray">
                                        <FormattedMessage id="test.resultFields.primary" />
                                      </Tag>
                                      <Tag type="gray">{entryScopeLabel}</Tag>
                                    </div>
                                  </Column>
                                  <Column
                                    lg={4}
                                    md={2}
                                    sm={2}
                                    className="test-additional-fields__actions"
                                  >
                                    <div className="test-additional-fields__reorder">
                                      <Button
                                        type="button"
                                        kind="ghost"
                                        size="sm"
                                        hasIconOnly
                                        renderIcon={ArrowUp}
                                        iconDescription={intl.formatMessage(
                                          {
                                            id: "test.additionalFields.moveFieldUp",
                                          },
                                          { name: field.displayName },
                                        )}
                                        disabled={
                                          hasUnplacedFields ||
                                          fieldPosition <= 0
                                        }
                                        onClick={() =>
                                          handleMoveField(fieldIndex, -1)
                                        }
                                      />
                                      <Button
                                        type="button"
                                        kind="ghost"
                                        size="sm"
                                        hasIconOnly
                                        renderIcon={ArrowDown}
                                        iconDescription={intl.formatMessage(
                                          {
                                            id: "test.additionalFields.moveFieldDown",
                                          },
                                          { name: field.displayName },
                                        )}
                                        disabled={
                                          hasUnplacedFields ||
                                          fieldPosition >= siblings.length - 1
                                        }
                                        onClick={() =>
                                          handleMoveField(fieldIndex, 1)
                                        }
                                      />
                                    </div>
                                  </Column>
                                </Grid>
                              </Section>
                            ) : (
                              <Section
                                className={`test-additional-fields__card${isEditable ? " test-additional-fields__card--editing" : ""}`}
                              >
                                <Grid
                                  fullWidth
                                  className="test-additional-fields__card-header"
                                >
                                  <Column lg={10} md={4} sm={4}>
                                    <Heading className="test-additional-fields__field-title">
                                      {field?.displayName ||
                                        intl.formatMessage({
                                          id: "test.additionalFields.unnamedField",
                                        })}
                                    </Heading>
                                    <div className="test-additional-fields__tags">
                                      <Tag type="gray">
                                        {getAdditionalFieldTypeLabel(
                                          intl,
                                          fieldType,
                                        )}
                                      </Tag>
                                      <Tag type="gray">{blockName}</Tag>
                                      <Tag type="gray">{entryScopeLabel}</Tag>
                                      <Tag type={isEditable ? "blue" : "gray"}>
                                        {intl.formatMessage({
                                          id: isEditable
                                            ? "test.additionalFields.status.editing"
                                            : "test.additionalFields.status.readOnly",
                                        })}
                                      </Tag>
                                    </div>
                                  </Column>
                                  <Column
                                    lg={6}
                                    md={4}
                                    sm={4}
                                    className="test-additional-fields__actions"
                                  >
                                    <Button
                                      kind="tertiary"
                                      size="sm"
                                      type="button"
                                      onClick={() =>
                                        isEditable
                                          ? handleStopEditAdditionalField(
                                              fieldIndex,
                                            )
                                          : handleStartEditAdditionalField(
                                              fieldIndex,
                                            )
                                      }
                                    >
                                      <FormattedMessage
                                        id={
                                          isEditable
                                            ? "label.button.ok"
                                            : "label.button.edit"
                                        }
                                      />
                                    </Button>
                                    <Button
                                      kind="danger--tertiary"
                                      size="sm"
                                      type="button"
                                      disabled={!isEditable}
                                      onClick={() =>
                                        handleDisableAdditionalField(fieldIndex)
                                      }
                                    >
                                      <FormattedMessage id="test.additionalFields.disableField" />
                                    </Button>
                                  </Column>
                                </Grid>
                                <Grid
                                  fullWidth
                                  className="test-additional-fields__sections"
                                >
                                  <Column lg={16} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <p className="test-additional-fields__section-title">
                                        <FormattedMessage id="test.additionalFields.group.identity" />
                                      </p>
                                      <Grid
                                        fullWidth
                                        className="test-additional-fields__controls"
                                      >
                                        <Column lg={8} md={8} sm={4}>
                                          <TextInput
                                            id={`additional-field-display-name-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.displayName",
                                            })}
                                            value={field?.displayName || ""}
                                            readOnly={!isEditable}
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "displayName",
                                                event.target.value,
                                              )
                                            }
                                          />
                                        </Column>
                                        <Column lg={4} md={4} sm={4}>
                                          <Select
                                            id={`additional-field-type-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.fieldType",
                                            })}
                                            value={fieldType}
                                            disabled={
                                              !isEditable ||
                                              structureLockedByData
                                            }
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "fieldType",
                                                event.target.value,
                                              )
                                            }
                                          >
                                            {FIELD_TYPE_OPTIONS.map(
                                              (typeOption) => (
                                                <SelectItem
                                                  key={`${fieldIndex}-${typeOption.value}`}
                                                  value={typeOption.value}
                                                  text={intl.formatMessage({
                                                    id: typeOption.labelId,
                                                    defaultMessage:
                                                      typeOption.defaultMessage,
                                                  })}
                                                />
                                              ),
                                            )}
                                          </Select>
                                        </Column>
                                        <Column lg={4} md={4} sm={4}>
                                          <TextInput
                                            id={`additional-field-key-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.fieldKey",
                                            })}
                                            value={field?.fieldKey || ""}
                                            readOnly={!isEditable}
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "fieldKey",
                                                event.target.value,
                                              )
                                            }
                                          />
                                        </Column>

                                        {fieldType === "USER" ? (
                                          <>
                                            <Column lg={8} md={4} sm={4}>
                                              <UserFieldPermissionConfig
                                                id={`user-task-${fieldIndex}`}
                                                value={field.userTask}
                                                module="results"
                                                onChange={(userTask) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "userTask",
                                                    userTask,
                                                  )
                                                }
                                                disabled={!isEditable}
                                              />
                                            </Column>
                                            <Column lg={8} md={4} sm={4}>
                                              <Select
                                                id={`additional-field-user-display-mode-${fieldIndex}`}
                                                labelText={intl.formatMessage({
                                                  id: "user.field.display.mode.label",
                                                  defaultMessage:
                                                    "Display user as",
                                                })}
                                                value={
                                                  field?.userDisplayMode ||
                                                  USER_DISPLAY_MODE_BOTH
                                                }
                                                disabled={!isEditable}
                                                onChange={(event) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "userDisplayMode",
                                                    event.target.value,
                                                  )
                                                }
                                              >
                                                <SelectItem
                                                  value={
                                                    USER_DISPLAY_MODE_INITIALS
                                                  }
                                                  text={intl.formatMessage({
                                                    id: "user.field.display.mode.initials",
                                                    defaultMessage:
                                                      "Initials only",
                                                  })}
                                                />
                                                <SelectItem
                                                  value={USER_DISPLAY_MODE_NAME}
                                                  text={intl.formatMessage({
                                                    id: "user.field.display.mode.name",
                                                    defaultMessage: "Name only",
                                                  })}
                                                />
                                                <SelectItem
                                                  value={USER_DISPLAY_MODE_BOTH}
                                                  text={intl.formatMessage({
                                                    id: "user.field.display.mode.both",
                                                    defaultMessage:
                                                      "Initials and name",
                                                  })}
                                                />
                                              </Select>
                                            </Column>
                                          </>
                                        ) : null}
                                      </Grid>
                                    </div>
                                  </Column>
                                  <Column lg={16} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <p className="test-additional-fields__section-title">
                                        <FormattedMessage id="test.additionalFields.group.placement" />
                                      </p>
                                      <Grid
                                        fullWidth
                                        className="test-additional-fields__controls"
                                      >
                                        <Column lg={8} md={4} sm={4}>
                                          <AdditionalFieldBlockSelector
                                            id={`additional-field-block-${fieldIndex}`}
                                            value={
                                              pendingBlockNames[fieldIndex] ||
                                              field.blockName
                                            }
                                            blocks={blockOptions}
                                            disabled={!isEditable}
                                            onChange={(name) =>
                                              setPendingBlockNames(
                                                (previous) => ({
                                                  ...previous,
                                                  [fieldIndex]: name,
                                                }),
                                              )
                                            }
                                          />
                                        </Column>
                                        <Column lg={4} md={4} sm={4}>
                                          <Select
                                            id={`additional-field-scope-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.entryScope",
                                              defaultMessage: "Entry Scope",
                                            })}
                                            value={
                                              field?.entryScope || "OFFICIAL"
                                            }
                                            disabled={!isEditable}
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "entryScope",
                                                event.target.value,
                                              )
                                            }
                                          >
                                            {entryScopeOptions.map(
                                              (scopeOption) => (
                                                <SelectItem
                                                  key={`${fieldIndex}-scope-${scopeOption}`}
                                                  value={scopeOption}
                                                  text={intl.formatMessage({
                                                    id:
                                                      scopeOption === "OFFICIAL"
                                                        ? "test.additionalFields.entryScope.official"
                                                        : "test.additionalFields.entryScope.preliminary",
                                                    defaultMessage:
                                                      scopeOption === "OFFICIAL"
                                                        ? "Official"
                                                        : "Preliminary",
                                                  })}
                                                />
                                              ),
                                            )}
                                          </Select>
                                        </Column>

                                        <Column lg={4} md={4} sm={4}>
                                          <p className="cds--label">
                                            <FormattedMessage id="test.additionalFields.fieldSortOrder" />
                                          </p>
                                          <div className="test-additional-fields__reorder">
                                            <Button
                                              type="button"
                                              kind="ghost"
                                              size="sm"
                                              hasIconOnly
                                              renderIcon={ArrowUp}
                                              iconDescription={intl.formatMessage(
                                                {
                                                  id: "test.additionalFields.moveFieldUp",
                                                },
                                                {
                                                  name:
                                                    field.displayName ||
                                                    intl.formatMessage({
                                                      id: "test.additionalFields.unnamedField",
                                                    }),
                                                },
                                              )}
                                              disabled={
                                                hasUnplacedFields ||
                                                pendingMove ||
                                                fieldPosition <= 0
                                              }
                                              onClick={() =>
                                                handleMoveField(fieldIndex, -1)
                                              }
                                            />
                                            <Button
                                              type="button"
                                              kind="ghost"
                                              size="sm"
                                              hasIconOnly
                                              renderIcon={ArrowDown}
                                              iconDescription={intl.formatMessage(
                                                {
                                                  id: "test.additionalFields.moveFieldDown",
                                                },
                                                {
                                                  name:
                                                    field.displayName ||
                                                    intl.formatMessage({
                                                      id: "test.additionalFields.unnamedField",
                                                    }),
                                                },
                                              )}
                                              disabled={
                                                hasUnplacedFields ||
                                                pendingMove ||
                                                fieldPosition >=
                                                  siblings.length - 1
                                              }
                                              onClick={() =>
                                                handleMoveField(fieldIndex, 1)
                                              }
                                            />
                                          </div>
                                        </Column>
                                      </Grid>
                                    </div>
                                  </Column>
                                  <Column lg={8} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <p className="test-additional-fields__section-title">
                                        <FormattedMessage id="test.additionalFields.group.defaults" />
                                      </p>
                                      <Grid
                                        fullWidth
                                        className="test-additional-fields__controls"
                                      >
                                        <Column lg={5} md={4} sm={4}>
                                          <TextInput
                                            id={`additional-field-default-value-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.defaultValue",
                                            })}
                                            value={
                                              fieldType === "DOCUMENT"
                                                ? ""
                                                : field?.defaultValue || ""
                                            }
                                            readOnly={
                                              !isEditable ||
                                              fieldType === "DOCUMENT"
                                            }
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "defaultValue",
                                                event.target.value,
                                              )
                                            }
                                          />
                                        </Column>
                                        <Column lg={3} md={4} sm={4}>
                                          <TextInput
                                            id={`additional-field-max-length-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.maxLength",
                                            })}
                                            type="number"
                                            value={
                                              fieldType === "DOCUMENT"
                                                ? ""
                                                : field?.maxLength || ""
                                            }
                                            readOnly={
                                              !isEditable ||
                                              fieldType === "DOCUMENT"
                                            }
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "maxLength",
                                                event.target.value,
                                              )
                                            }
                                          />
                                        </Column>
                                      </Grid>
                                    </div>
                                  </Column>
                                  <Column lg={8} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <p className="test-additional-fields__section-title">
                                        <FormattedMessage id="test.additionalFields.group.behavior" />
                                      </p>
                                      <Grid
                                        fullWidth
                                        className="test-additional-fields__controls"
                                      >
                                        {" "}
                                        <Column lg={8} md={4} sm={4}>
                                          <Checkbox
                                            id={`additional-field-required-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.required",
                                            })}
                                            checked={field?.required === true}
                                            disabled={!isEditable}
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "required",
                                                event.target.checked,
                                              )
                                            }
                                          />
                                        </Column>
                                        <Column lg={8} md={4} sm={4}>
                                          <Checkbox
                                            id={`additional-field-validation-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.includeInValidation",
                                              defaultMessage:
                                                "Include In Validation",
                                            })}
                                            checked={
                                              field?.includeInValidation !==
                                              false
                                            }
                                            disabled={
                                              !isEditable ||
                                              field?.entryScope ===
                                                "PRELIMINARY"
                                            }
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "includeInValidation",
                                                event.target.checked,
                                              )
                                            }
                                          />
                                        </Column>
                                      </Grid>
                                    </div>
                                  </Column>{" "}
                                  <Column lg={16} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <ResultFieldConditions
                                        idPrefix={`additional-field-conditions-${fieldIndex}`}
                                        field={field}
                                        disabled={!isEditable}
                                        fields={normalizedAdditionalFields
                                          .filter(
                                            (candidate, index) =>
                                              index !== fieldIndex &&
                                              candidate.active !== false &&
                                              candidate.fieldType !==
                                                "DOCUMENT" &&
                                              normalizeAdditionalFieldKey(
                                                candidate,
                                              ),
                                          )
                                          .map((candidate) => ({
                                            ...candidate,
                                            fieldKey:
                                              normalizeAdditionalFieldKey(
                                                candidate,
                                              ),
                                            options: (
                                              candidate.options || []
                                            ).map((option) => ({
                                              ...option,
                                              optionKey:
                                                option.optionKey ||
                                                toCodeCandidate(
                                                  option.optionLabel,
                                                ),
                                            })),
                                          }))}
                                        onChange={(metadataJson) =>
                                          handleAdditionalFieldChange(
                                            fieldIndex,
                                            "metadataJson",
                                            metadataJson,
                                          )
                                        }
                                      />
                                    </div>
                                  </Column>
                                  {fieldType === "DOCUMENT" && (
                                    <Column lg={16} md={8} sm={4}>
                                      <div className="test-additional-fields__section">
                                        <p className="test-additional-fields__section-title">
                                          <FormattedMessage id="test.additionalFields.group.document" />
                                        </p>
                                        <Grid
                                          fullWidth
                                          className="test-additional-fields__controls"
                                        >
                                          <Column lg={8} md={4} sm={4}>
                                            <TextInput
                                              id={`additional-field-document-accept-${fieldIndex}`}
                                              labelText={intl.formatMessage({
                                                id: "order.additional.fields.document.accept",
                                              })}
                                              value={
                                                field?.documentAccept || ""
                                              }
                                              readOnly={!isEditable}
                                              onChange={(event) =>
                                                handleAdditionalFieldChange(
                                                  fieldIndex,
                                                  "documentAccept",
                                                  event.target.value,
                                                )
                                              }
                                            />
                                            <p
                                              style={{
                                                fontSize: "0.75rem",
                                                color: "#6f6f6f",
                                                marginTop: "0.25rem",
                                              }}
                                            >
                                              {intl.formatMessage({
                                                id: "order.additional.fields.document.accept.helper",
                                              })}
                                            </p>
                                          </Column>
                                          <Column lg={4} md={4} sm={4}>
                                            <TextInput
                                              id={`additional-field-document-max-size-${fieldIndex}`}
                                              labelText={intl.formatMessage({
                                                id: "order.additional.fields.document.maxSizeMb",
                                              })}
                                              type="number"
                                              value={
                                                field?.documentMaxSizeMb || ""
                                              }
                                              readOnly={!isEditable}
                                              onChange={(event) =>
                                                handleAdditionalFieldChange(
                                                  fieldIndex,
                                                  "documentMaxSizeMb",
                                                  event.target.value,
                                                )
                                              }
                                            />
                                          </Column>
                                        </Grid>
                                      </div>
                                    </Column>
                                  )}
                                  <Column lg={16} md={8} sm={4}>
                                    <div className="test-additional-fields__section">
                                      <p className="test-additional-fields__section-title">
                                        <FormattedMessage id="test.additionalFields.group.tubes" />
                                      </p>
                                      <Grid
                                        fullWidth
                                        className="test-additional-fields__controls"
                                      >
                                        <Column lg={4} md={4} sm={4}>
                                          <TextInput
                                            id={`additional-field-tube-activation-${fieldIndex}`}
                                            labelText={intl.formatMessage({
                                              id: "test.additionalFields.tubeActivationCount",
                                              defaultMessage:
                                                "Tube activation count",
                                            })}
                                            type="number"
                                            min="1"
                                            value={
                                              field?.tubeActivationCount || ""
                                            }
                                            readOnly={!isEditable}
                                            onChange={(event) =>
                                              handleAdditionalFieldChange(
                                                fieldIndex,
                                                "tubeActivationCount",
                                                event.target.value,
                                              )
                                            }
                                          />
                                        </Column>
                                        <Column lg={12} md={8} sm={4}>
                                          <Grid
                                            fullWidth
                                            className="test-additional-fields__controls"
                                          >
                                            {" "}
                                            {String(
                                              fieldType || "",
                                            ).toUpperCase() === "NUMBER" && (
                                              <>
                                                <Column lg={6} md={4} sm={4}>
                                                  <Checkbox
                                                    id={`additional-field-tube-selector-${fieldIndex}`}
                                                    labelText={intl.formatMessage(
                                                      {
                                                        id: "test.additionalFields.tubeSelector",
                                                        defaultMessage:
                                                          "Tube selector",
                                                      },
                                                    )}
                                                    checked={
                                                      field?.tubeSelectorEnabled ===
                                                      true
                                                    }
                                                    disabled={!isEditable}
                                                    onChange={(event) =>
                                                      handleAdditionalFieldChange(
                                                        fieldIndex,
                                                        "tubeSelectorEnabled",
                                                        event.target.checked,
                                                      )
                                                    }
                                                  />
                                                </Column>
                                                <Column lg={6} md={4} sm={4}>
                                                  <Checkbox
                                                    id={`additional-field-tube-source-${fieldIndex}`}
                                                    labelText={intl.formatMessage(
                                                      {
                                                        id: "test.additionalFields.tubeQuantitySource",
                                                        defaultMessage:
                                                          "Tube quantity source",
                                                      },
                                                    )}
                                                    checked={
                                                      field?.tubeQuantitySource ===
                                                      true
                                                    }
                                                    disabled={!isEditable}
                                                    onChange={(event) =>
                                                      handleAdditionalFieldChange(
                                                        fieldIndex,
                                                        "tubeQuantitySource",
                                                        event.target.checked,
                                                      )
                                                    }
                                                  />
                                                </Column>
                                              </>
                                            )}
                                            <Column lg={6} md={4} sm={4}>
                                              <Checkbox
                                                id={`additional-field-child-tube-usage-block-${fieldIndex}`}
                                                labelText={intl.formatMessage({
                                                  id: "test.additionalFields.childTubeUsageBlock",
                                                  defaultMessage:
                                                    "Participates in child tube usage",
                                                })}
                                                checked={
                                                  field?.childTubeUsageBlockEnabled ===
                                                  true
                                                }
                                                disabled={!isEditable}
                                                onChange={(event) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "childTubeUsageBlockEnabled",
                                                    event.target.checked,
                                                  )
                                                }
                                              />
                                            </Column>
                                            <Column lg={6} md={4} sm={4}>
                                              <Checkbox
                                                id={`additional-field-tube-label-${fieldIndex}`}
                                                labelText={intl.formatMessage({
                                                  id: "test.additionalFields.tubeLabel",
                                                  defaultMessage:
                                                    "Generate tube label",
                                                })}
                                                checked={
                                                  field?.tubeLabelEnabled ===
                                                  true
                                                }
                                                disabled={!isEditable}
                                                onChange={(event) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "tubeLabelEnabled",
                                                    event.target.checked,
                                                  )
                                                }
                                              />
                                            </Column>
                                          </Grid>
                                        </Column>
                                      </Grid>
                                    </div>
                                  </Column>
                                  {String(fieldType || "").toUpperCase() ===
                                    "NUMBER" &&
                                    field?.tubeSelectorEnabled === true && (
                                      <Column lg={16} md={8} sm={4}>
                                        <div className="test-additional-fields__section">
                                          <p className="test-additional-fields__section-title">
                                            <FormattedMessage id="test.additionalFields.group.tubeSelector" />
                                          </p>
                                          <Grid
                                            fullWidth
                                            className="test-additional-fields__controls"
                                          >
                                            <Column lg={4} md={4} sm={4}>
                                              <TextInput
                                                id={`additional-field-tube-selector-min-${fieldIndex}`}
                                                labelText={intl.formatMessage({
                                                  id: "test.additionalFields.tubeSelectorMin",
                                                  defaultMessage: "Tube min",
                                                })}
                                                type="number"
                                                min="1"
                                                value={
                                                  field?.tubeSelectorMin || "1"
                                                }
                                                readOnly={!isEditable}
                                                onChange={(event) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "tubeSelectorMin",
                                                    event.target.value,
                                                  )
                                                }
                                              />
                                            </Column>
                                            <Column lg={4} md={4} sm={4}>
                                              <TextInput
                                                id={`additional-field-tube-selector-max-${fieldIndex}`}
                                                labelText={intl.formatMessage({
                                                  id: "test.additionalFields.tubeSelectorMax",
                                                  defaultMessage: "Tube max",
                                                })}
                                                type="number"
                                                min="1"
                                                value={
                                                  field?.tubeSelectorMax || "2"
                                                }
                                                readOnly={!isEditable}
                                                onChange={(event) =>
                                                  handleAdditionalFieldChange(
                                                    fieldIndex,
                                                    "tubeSelectorMax",
                                                    event.target.value,
                                                  )
                                                }
                                              />
                                            </Column>
                                          </Grid>
                                        </div>
                                      </Column>
                                    )}
                                  {supportsOptions && (
                                    <Column lg={16} md={8} sm={4}>
                                      <div className="test-additional-fields__section">
                                        <AdditionalFieldOptionsEditor
                                          idPrefix={`additional-field-${fieldIndex}`}
                                          options={field?.options || []}
                                          locked={
                                            !isEditable || structureLockedByData
                                          }
                                          allowOptionManagement={isEditable}
                                          onOptionActiveChange={(
                                            optionIndex,
                                            active,
                                          ) =>
                                            handleFieldOptionChange(
                                              fieldIndex,
                                              optionIndex,
                                              "active",
                                              active,
                                            )
                                          }
                                          onAddOption={() =>
                                            handleAddFieldOption(fieldIndex)
                                          }
                                          onOptionLabelChange={(
                                            optionIndex,
                                            nextLabel,
                                          ) =>
                                            handleFieldOptionChange(
                                              fieldIndex,
                                              optionIndex,
                                              "optionLabel",
                                              nextLabel,
                                            )
                                          }
                                          onRemoveOption={(optionIndex) =>
                                            handleRemoveFieldOption(
                                              fieldIndex,
                                              optionIndex,
                                            )
                                          }
                                        />
                                      </div>
                                    </Column>
                                  )}
                                </Grid>
                              </Section>
                            )}
                          </div>
                        );
                      },
                    )}
                    <Button
                      type="button"
                      kind="tertiary"
                      size="sm"
                      onClick={handleAddAdditionalField}
                    >
                      <FormattedMessage id="test.additionalFields.addField" />
                    </Button>
                    <div ref={additionalFieldsEndRef} />
                    {inactiveAdditionalFields.length > 0 && (
                      <div style={{ marginTop: "1rem" }}>
                        <Heading level={6} size="compact-01">
                          <FormattedMessage id="test.additionalFields.disabled.title" />
                        </Heading>
                        <p
                          style={{
                            marginTop: "0.25rem",
                            marginBottom: "0.75rem",
                            fontSize: "0.875rem",
                            color: "#525252",
                          }}
                        >
                          <FormattedMessage id="test.additionalFields.disabled.description" />
                        </p>
                        {inactiveAdditionalFields.map(
                          ({ field, fieldIndex }) => (
                            <Section
                              key={`inactive-additional-field-${fieldIndex}`}
                              style={{
                                border: "1px solid #e0e0e0",
                                padding: "0.75rem",
                                marginTop: "0.5rem",
                                opacity: 0.8,
                              }}
                            >
                              <Grid condensed fullWidth>
                                <Column lg={8} md={4} sm={4}>
                                  <p style={{ marginBottom: "0.25rem" }}>
                                    <strong>{field?.displayName || "-"}</strong>
                                  </p>
                                  <div
                                    style={{
                                      display: "flex",
                                      flexWrap: "wrap",
                                      gap: "0.5rem",
                                    }}
                                  >
                                    <Tag type="blue">
                                      {field?.fieldType || "TEXT"}
                                    </Tag>
                                    <Tag type="cool-gray">
                                      {field?.blockName || defaultOfficialBlock}
                                    </Tag>
                                    <Tag type="warm-gray">
                                      {field?.fieldKey || "-"}
                                    </Tag>
                                  </div>
                                </Column>
                                <Column lg={8} md={4} sm={4}>
                                  <div
                                    style={{
                                      display: "flex",
                                      justifyContent: "flex-end",
                                      gap: "0.5rem",
                                    }}
                                  >
                                    <Button
                                      kind="tertiary"
                                      size="sm"
                                      type="button"
                                      onClick={() =>
                                        handleEnableAdditionalField(fieldIndex)
                                      }
                                    >
                                      <FormattedMessage id="button.activate" />
                                    </Button>
                                  </div>
                                </Column>
                              </Grid>
                            </Section>
                          ),
                        )}
                      </div>
                    )}
                  </div>
                  <br />
                  <div>
                    {(!hideUncheckedStatusToggles ||
                      values?.antimicrobialResistance === "Y") && (
                      <Checkbox
                        labelText={
                          <FormattedMessage id="test.antimicrobialResistance" />
                        }
                        id="antimicrobial-resistance"
                        name="antimicrobialResistance"
                        onChange={handleAntimicrobialResistance}
                        checked={values?.antimicrobialResistance === "Y"}
                      />
                    )}
                    {(!hideUncheckedStatusToggles ||
                      values?.active === "Y") && (
                      <Checkbox
                        labelText={
                          <FormattedMessage id="dictionary.category.isActive" />
                        }
                        id="is-active"
                        name="active"
                        onChange={handleIsActive}
                        checked={values?.active === "Y"}
                      />
                    )}
                    {(!hideUncheckedStatusToggles ||
                      values?.orderable === "Y") && (
                      <Checkbox
                        labelText={<FormattedMessage id="label.orderable" />}
                        id="orderable"
                        name="orderable"
                        onChange={handleOrderable}
                        checked={values?.orderable === "Y"}
                      />
                    )}
                    <Checkbox
                      labelText={
                        <FormattedMessage id="test.directSampleUsage" />
                      }
                      id="direct-sample-usage-enabled"
                      name="directSampleUsageEnabled"
                      onChange={handleDirectSampleUsage}
                      checked={values?.directSampleUsageEnabled === "Y"}
                      disabled={values?.activeChildDependency === true}
                    />
                    {values?.activeChildDependency === true && (
                      <p
                        style={{
                          marginTop: "0.25rem",
                          marginBottom: "0.5rem",
                        }}
                      >
                        <FormattedMessage id="test.directSampleUsage.disabledForChild" />
                      </p>
                    )}
                    <Checkbox
                      labelText={
                        <FormattedMessage id="test.allowProcessingInAlternateFlow" />
                      }
                      id="allow-processing-in-alternate-flow"
                      name="allowProcessingInAlternateFlow"
                      checked={values?.allowProcessingInAlternateFlow === "Y"}
                      onChange={(_event, { checked }) =>
                        setFieldValue(
                          "allowProcessingInAlternateFlow",
                          checked ? "Y" : "N",
                        )
                      }
                    />
                    <>
                      <Checkbox
                        labelText={
                          <FormattedMessage id="test.skipValidationWhenParentComplete" />
                        }
                        id="skip-validation-when-parent-complete"
                        name="skipValidationWhenParentComplete"
                        onChange={handleSkipValidationWhenParentComplete}
                        checked={
                          values?.skipValidationWhenParentComplete === "Y"
                        }
                        disabled={values?.activeParentDependency !== true}
                      />
                      {values?.activeParentDependency !== true && (
                        <p
                          style={{
                            marginTop: "0.25rem",
                            marginBottom: "0.5rem",
                          }}
                        >
                          <FormattedMessage id="test.skipValidationWhenParentComplete.disabledForNonParent" />
                        </p>
                      )}
                    </>
                  </div>
                </Column>
              </Grid>
              <br />
              <Grid fullWidth={true}>
                <Column lg={16} md={8} sm={4}>
                  <Button type="button" onClick={triggerValidationFeedback}>
                    <FormattedMessage id="next.action.button" />
                  </Button>{" "}
                  <Button
                    onClick={() => handlePreviousStep(values)}
                    kind="tertiary"
                    type="button"
                  >
                    <FormattedMessage id="back.action.button" />
                  </Button>
                </Column>
              </Grid>
            </Form>
          );
        }}
      </Formik>
    </>
  );
};

export const StepFourSelectSampleTypeAndTestDisplayOrder = ({
  formData,
  setFormData,
  handleNextStep,
  handlePreviousStep,
  sampleTypeList,
  setSampleTypeList,
  selectedSampleTypeList,
  setSelectedSampleTypeList,
  sampleTestTypeToGetTagList,
  setSampleTestTypeToGetTagList,
  selectedSampleType,
  setSelectedSampleType,
  selectedSampleTypeResp,
  setSelectedSampleTypeResp,
  currentStep,
}) => {
  const intl = useIntl();

  const handleSubmit = (values) => {
    handleNextStep(values, true);
  };

  useEffect(() => {
    if (!selectedSampleTypeResp.length) {
      return;
    }

    setFormData((prev) => {
      const transformed = selectedSampleTypeResp.map((resp) => ({
        typeId: String(resp.sampleTypeId),
        tests: (resp.tests || []).map((t) => ({ id: Number(t.id) })),
      }));

      return {
        ...prev,
        sampleTypes: transformed,
      };
    });
  }, [selectedSampleTypeResp]);

  return (
    <>
      {currentStep === 3 ? (
        <>
          <Formik
            initialValues={formData}
            validationSchema={Yup.object({
              sampleTypes: Yup.array()
                // .min(1, "At least one sample type must be selected")
                .of(
                  Yup.object().shape({
                    // id: Yup.string().required("Sample Type ID is required"),
                    // value: Yup.string().required(
                    //   "Sample Type Value is required",
                    // ),
                    typeId: Yup.string().required("Sample Type ID is required"),
                    tests: Yup.array().of(
                      Yup.object().shape({
                        id: Yup.number().required(),
                      }),
                    ),
                  }),
                )
                .nullable(),
            })}
            enableReinitialize={true}
            validateOnChange={true}
            validateOnBlur={true}
            onSubmit={(values, actions) => {
              handleSubmit(values);
              actions.setSubmitting(false);
            }}
          >
            {({
              values,
              handleChange,
              handleBlur,
              touched,
              errors,
              setFieldValue,
            }) => {
              const handleSampleTypeListSelectIdTestTag = (e) => {
                const selectedId = e.target.value;
                const selectedSampleTypeObject = sampleTypeList.find(
                  (type) => type.id === selectedId,
                );

                if (!selectedSampleTypeObject) return;

                const isAlreadySelected = selectedSampleType.some(
                  (type) => type.id === selectedSampleTypeObject.id,
                );

                if (!isAlreadySelected) {
                  const updatedList = [
                    ...selectedSampleTypeList,
                    selectedSampleTypeObject,
                  ];
                  setSelectedSampleTypeList(updatedList);
                  setSampleTestTypeToGetTagList((prev) => [
                    ...prev,
                    selectedSampleTypeObject,
                  ]);
                  setSelectedSampleType((prev) => [
                    ...prev,
                    selectedSampleTypeObject,
                  ]);
                }
              };

              const handleRemoveSampleTypeListSelectIdTestTag = (index) => {
                setSampleTestTypeToGetTagList((prev) => {
                  const updated = [...prev];
                  const removedItem = updated.splice(index, 1)[0];
                  const removedId = removedItem?.id;

                  setSelectedSampleType((prev) =>
                    prev.filter((item) => item.id !== removedId),
                  );
                  setSelectedSampleTypeResp((prev) =>
                    prev.filter((item) => item.sampleTypeId !== removedId),
                  );
                  setSelectedSampleTypeList((prev) =>
                    prev.filter((item) => item.id !== removedId),
                  );

                  return updated;
                });
              };

              return (
                <Form>
                  <Grid fullWidth={true}>
                    <Column lg={6} md={2} sm={4}>
                      <FormattedMessage id="sample.type" />
                      <br />
                      <Select
                        onBlur={handleBlur}
                        id={`select-sample-type`}
                        name="sampleTypes"
                        hideLabel
                        required
                        onChange={(e) => handleSampleTypeListSelectIdTestTag(e)}
                        invalid={touched.sampleTypes && !!errors.sampleTypes}
                        invalidText={touched.sampleTypes && errors.sampleTypes}
                      >
                        <SelectItem
                          value="0"
                          text={intl.formatMessage({
                            id: "sample.type.select.placeholder",
                            defaultMessage: "Select Sample Type",
                          })}
                        />
                        {sampleTypeList?.map((test) => (
                          <SelectItem
                            key={test.id}
                            value={test.id}
                            text={`${test.value}`}
                          />
                        ))}
                      </Select>
                      <br />
                      {sampleTestTypeToGetTagList &&
                      sampleTestTypeToGetTagList.length > 0 ? (
                        <div style={{ marginBottom: "1.188rem" }}>
                          <>
                            {sampleTestTypeToGetTagList.map(
                              (section, index) => (
                                <Tag
                                  filter
                                  key={`testTags_${index}`}
                                  onClose={() =>
                                    handleRemoveSampleTypeListSelectIdTestTag(
                                      index,
                                    )
                                  }
                                  style={{ marginRight: "0.5rem" }}
                                  type={"green"}
                                >
                                  {String(section.value)}
                                </Tag>
                              ),
                            )}
                          </>
                        </div>
                      ) : (
                        <></>
                      )}
                      <br />
                    </Column>
                    <Column lg={10} md={6} sm={4}>
                      <Section>
                        <Section>
                          <Section>
                            <Heading>
                              <FormattedMessage id="label.test.display.order" />
                            </Heading>
                          </Section>
                        </Section>
                      </Section>
                      <br />
                      {Array.isArray(selectedSampleTypeResp) &&
                      selectedSampleTypeResp.length > 0 ? (
                        selectedSampleTypeResp.map((item) => (
                          <div key={item.sampleTypeId}>
                            <div className="gridBoundary">
                              <Section>
                                <CustomCommonSortableOrderList
                                  key={item.sampleTypeId}
                                  test={item.tests}
                                  onSort={(updatedList) => {
                                    const updatedResp =
                                      selectedSampleTypeResp.map(
                                        (sampleType) =>
                                          sampleType.sampleTypeId ===
                                          item.sampleTypeId
                                            ? {
                                                ...sampleType,
                                                tests: updatedList,
                                              }
                                            : sampleType,
                                      );

                                    setSelectedSampleTypeResp(updatedResp);
                                  }}
                                  disableSorting={false}
                                />
                              </Section>
                            </div>
                            <br />
                          </div>
                        ))
                      ) : (
                        <></>
                      )}
                    </Column>
                  </Grid>
                  <br />
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Button type="submit">
                        <FormattedMessage id="next.action.button" />
                      </Button>{" "}
                      <Button
                        onClick={() => handlePreviousStep(values)}
                        kind="tertiary"
                        type="button"
                      >
                        <FormattedMessage id="back.action.button" />
                      </Button>
                    </Column>
                  </Grid>
                </Form>
              );
            }}
          </Formik>
        </>
      ) : (
        <></>
      )}
    </>
  );
};

export const StepFiveSelectListOptionsAndResultOrder = ({
  formData,
  handleNextStep,
  handlePreviousStep,
  groupedDictionaryList,
  setGroupedDictionaryList,
  selectedGroupedDictionaryList,
  setSelectedGroupedDictionaryList,
  resultTypeList,
  dictionaryList,
  setDictionaryList,
  dictionaryListTag,
  setDictionaryListTag,
  selectedResultTypeList,
  resultTypeCodes,
  setSelectedResultTypeList,
  singleSelectDictionaryList,
  setSingleSelectDictionaryList,
  multiSelectDictionaryList,
  setMultiSelectDictionaryList,
  multiSelectDictionaryListTag,
  setMultiSelectDictionaryListTag,
  currentStep,
  setCurrentStep,
}) => {
  const handleSubmit = (values) => {
    handleNextStep(values, true);
  };
  const fallbackResultTypeCode =
    resultTypeCodes.find(
      (item) => String(item.id) === String(formData?.resultType || ""),
    )?.value || "";
  const selectedResultTypeCode =
    selectedResultTypeList?.code || fallbackResultTypeCode;
  return (
    <>
      {currentStep === 4 &&
      formData?.resultActive !== false &&
      ["D", "M", "C"].includes(selectedResultTypeCode) ? (
        <>
          <Formik
            initialValues={formData}
            validationSchema={Yup.object({
              dictionary: Yup.array()
                .min(1, "At least one dictionary option must be selected")
                .of(
                  Yup.object().shape({
                    id: Yup.string().required(),
                    // qualified: Yup.string().oneOf(["Y", "N"]),
                    qualified: Yup.string().required(),
                  }),
                ),
              // .test(
              //   "at-least-one-qualified",
              //   "At least one dictionary item must be qualified as 'Y'",
              //   (arr) => arr && arr.some((item) => item.qualified === "Y"),
              // ),
              dictionaryReference: Yup.string(),
              // .required(
              //   "Dictionary Reference is required",
              // ),
              defaultTestResult: Yup.string(),
              // .required(
              //   "Dictionary Default is required",
              // ),
            })}
            enableReinitialize={true}
            validateOnChange={true}
            validateOnBlur={true}
            onSubmit={(values, actions) => {
              const transformedDictionary = Array.from(
                new Map(
                  (values.dictionary || []).map((item) => [
                    String(item.id),
                    {
                      id: String(item.id),
                      qualified: item.qualified === "Y" ? "Y" : "N",
                    },
                  ]),
                ).values(),
              );

              const payload = {
                ...values,
                dictionary: transformedDictionary,
              };
              handleSubmit(payload);
              actions.setSubmitting(false);
            }}
          >
            {({
              values,
              handleChange,
              handleBlur,
              touched,
              errors,
              setFieldValue,
            }) => {
              const handelSelectListOptions = (e) => {
                const selectedId = e.target.value;
                if (!selectedId || selectedId === "0") return;

                const selectedObject = dictionaryList.find(
                  (item) => item.id === selectedId,
                );

                if (!selectedObject) return;

                setSingleSelectDictionaryList((prev) =>
                  prev.some(
                    (item) => String(item.id) === String(selectedObject.id),
                  )
                    ? prev
                    : [...prev, selectedObject],
                );

                setMultiSelectDictionaryList((prev) =>
                  prev.some(
                    (item) => String(item.id) === String(selectedObject.id),
                  )
                    ? prev
                    : [...prev, selectedObject],
                );

                setDictionaryListTag((prev) =>
                  prev.some(
                    (item) => String(item.id) === String(selectedObject.id),
                  )
                    ? prev
                    : [...prev, selectedObject],
                );

                if (
                  selectedObject &&
                  !values.dictionary?.some(
                    (item) => item.id === selectedObject.id,
                  )
                ) {
                  setFieldValue("dictionary", [
                    ...(values.dictionary || []),
                    { id: selectedObject.id, qualified: "N" },
                  ]);
                }
              };

              const handleSelectQualifiersTag = (e) => {
                const selectedId = e.target.value;

                const selectedObject = multiSelectDictionaryList.find(
                  (item) => item.id === selectedId,
                );

                if (!selectedObject) return;

                setMultiSelectDictionaryListTag((prev) =>
                  prev.some((item) => item.id === selectedObject.id)
                    ? prev
                    : [...prev, selectedObject],
                );

                setFieldValue(
                  "dictionary",
                  (values.dictionary || []).map((item) => ({
                    ...item,
                    qualified:
                      item.id === selectedObject.id ? "Y" : item.qualified,
                  })),
                );
              };

              const handleRemoveMultiSelectDictionaryListTagSelectIdTestTag = (
                index,
              ) => {
                setMultiSelectDictionaryListTag((prevTags) => {
                  const updatedTags = prevTags.filter(
                    (_, idx) => idx !== index,
                  );

                  return updatedTags;
                });

                setMultiSelectDictionaryList((prevList) =>
                  prevList.filter((_, idx) => idx !== index),
                );

                setFieldValue(
                  "dictionary",
                  values.dictionary.filter((_, idx) => idx !== index),
                );
              };

              const handleRemoveDictionaryListSelectIdTestTag = (index) => {
                setDictionaryListTag((prevTags) => {
                  const updatedTags = prevTags.filter(
                    (_, idx) => idx !== index,
                  );

                  return updatedTags;
                });

                setSingleSelectDictionaryList((prevList) =>
                  prevList.filter((_, idx) => idx !== index),
                );

                setMultiSelectDictionaryList((prevList) =>
                  prevList.filter((_, idx) => idx !== index),
                );

                setFieldValue(
                  "dictionary",
                  values.dictionary.filter((_, idx) => idx !== index),
                );
              };

              return (
                <Form>
                  <Grid>
                    <Column lg={8} md={8} sm={4}>
                      <FormattedMessage id="label.select.list.options" />
                      <br />
                      <Select
                        onBlur={handleBlur}
                        id={`select-list-options`}
                        name="dictionary"
                        hideLabel
                        required
                        onChange={(e) => handelSelectListOptions(e)}
                        invalid={touched.dictionary && !!errors.dictionary}
                        invalidText={touched.dictionary && errors.dictionary}
                        value="0"
                      >
                        <SelectItem value="0" text="Select List Option" />
                        {dictionaryList?.map((test) => (
                          <SelectItem
                            key={test.id}
                            value={test.id}
                            text={`${test.value}`}
                          />
                        ))}
                      </Select>
                      <br />
                      {dictionaryListTag && dictionaryListTag.length ? (
                        <div style={{ marginBottom: "1.188rem" }}>
                          <>
                            {dictionaryListTag.map((dict, index) => (
                              <Tag
                                filter
                                key={`list-options_${dict.id}_${index}`}
                                onClose={() =>
                                  handleRemoveDictionaryListSelectIdTestTag(
                                    index,
                                  )
                                }
                                style={{ marginRight: "0.5rem" }}
                                type={"green"}
                              >
                                {dict.value}
                              </Tag>
                            ))}
                          </>
                        </div>
                      ) : (
                        <></>
                      )}
                      <br />
                    </Column>
                    <Column lg={8} md={8} sm={4}>
                      <Section>
                        <Section>
                          <Section>
                            <Heading>
                              <FormattedMessage id="label.result.order" />
                            </Heading>
                          </Section>
                        </Section>
                      </Section>
                      {singleSelectDictionaryList &&
                        singleSelectDictionaryList?.length > 0 && (
                          <CustomCommonSortableOrderList
                            test={singleSelectDictionaryList}
                            disableSorting={false}
                            onSort={(updatedList) => {
                              setSingleSelectDictionaryList(updatedList);

                              const updatedFormikValues = updatedList.map(
                                (item) => ({
                                  id: item.id,
                                  qualified:
                                    values.dictionary.find(
                                      (d) => d.id === item.id,
                                    )?.qualified || "N",
                                }),
                              );

                              setFieldValue("dictionary", updatedFormikValues);
                            }}
                          />
                        )}
                      <br />
                      <br />
                      <FormattedMessage id="label.reference.value" />
                      <br />
                      <Select
                        onBlur={handleBlur}
                        id={`select-reference-value`}
                        name="dictionaryReference"
                        hideLabel
                        onChange={(e) =>
                          setFieldValue("dictionaryReference", e.target.value)
                        }
                        invalid={
                          touched.dictionaryReference &&
                          !!errors.dictionaryReference
                        }
                        invalidText={
                          touched.dictionaryReference &&
                          errors.dictionaryReference
                        }
                        value={values.dictionaryReference}
                      >
                        <SelectItem value="0" text="Select Reference Value" />
                        {singleSelectDictionaryList?.map((test) => (
                          <SelectItem
                            key={test.id}
                            value={test.id}
                            text={`${test.value}`}
                          />
                        ))}
                      </Select>
                      <br />
                      <br />
                      <FormattedMessage id="label.default.result" />
                      <br />
                      <Select
                        onBlur={handleBlur}
                        id={`select-default-result`}
                        name="defaultTestResult"
                        hideLabel
                        onChange={(e) =>
                          setFieldValue("defaultTestResult", e.target.value)
                        }
                        invalid={
                          touched.defaultTestResult &&
                          !!errors.defaultTestResult
                        }
                        invalidText={
                          touched.defaultTestResult && errors.defaultTestResult
                        }
                        value={values.defaultTestResult}
                      >
                        <SelectItem
                          value="0"
                          text="Select Single Dictionary List"
                        />
                        {singleSelectDictionaryList?.map((test) => (
                          <SelectItem
                            key={test.id}
                            value={test.id}
                            text={`${test.value}`}
                          />
                        ))}
                      </Select>
                      <br />
                      <br />
                      <FormattedMessage id="label.qualifiers" />
                      <br />
                      <Select
                        onBlur={handleBlur}
                        id={`select-qualifiers`}
                        hideLabel
                        onChange={(e) => {
                          handleSelectQualifiersTag(e);
                        }}
                        invalid={
                          touched.dictionary &&
                          (typeof errors.dictionary === "string" ||
                            (Array.isArray(errors.dictionary) &&
                              errors.dictionary.some(
                                (item) => item.qualified === "Y",
                              )))
                        }
                        invalidText={
                          touched.dictionary &&
                          (typeof errors.dictionary === "string"
                            ? errors.dictionary
                            : Array.isArray(errors.dictionary) &&
                                errors.dictionary.some(
                                  (item) => item.qualified === "Y",
                                )
                              ? "At least one dictionary item must be qualified as 'Y'"
                              : "")
                        }
                        value="0"
                        name="dictionary"
                      >
                        <SelectItem
                          value="0"
                          text="Select Multi Dictionary List"
                        />
                        {multiSelectDictionaryList?.map((test) => (
                          <SelectItem
                            key={test.id}
                            value={test.id}
                            text={`${test.value}`}
                          />
                        ))}
                      </Select>
                      <br />
                      {multiSelectDictionaryListTag &&
                      multiSelectDictionaryListTag.length ? (
                        <div style={{ marginBottom: "1.188rem" }}>
                          <>
                            {multiSelectDictionaryListTag.map((dict, index) => (
                              <Tag
                                filter
                                key={`qualifiers_${index}`}
                                onClose={() =>
                                  handleRemoveMultiSelectDictionaryListTagSelectIdTestTag(
                                    index,
                                  )
                                }
                                style={{ marginRight: "0.5rem" }}
                                type={"green"}
                              >
                                {dict.value}
                              </Tag>
                            ))}
                          </>
                        </div>
                      ) : (
                        <></>
                      )}
                      <br />
                    </Column>
                  </Grid>
                  <br />
                  <hr />
                  <br />
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Section>
                        <Section>
                          <Section>
                            <Heading>
                              <FormattedMessage id="label.existing.test.sets" />
                            </Heading>
                          </Section>
                        </Section>
                      </Section>
                    </Column>
                  </Grid>
                  <br />
                  <hr />
                  <br />
                  <Grid fullWidth={true}>
                    {groupedDictionaryList &&
                      groupedDictionaryList.map((gdl, index) => {
                        return (
                          <Column
                            style={{ margin: "2px" }}
                            key={`grouped-dictionary-list-${index}`}
                            lg={4}
                            md={4}
                            sm={4}
                          >
                            <ClickableTile
                              onClick={() => {
                                setDictionaryListTag([]);
                                setMultiSelectDictionaryListTag([]);

                                setSelectedGroupedDictionaryList(
                                  gdl.map((gdlVal) => gdlVal.id),
                                );

                                setMultiSelectDictionaryList(
                                  gdl.map((gdlVal) => ({
                                    id: gdlVal.id,
                                    value: gdlVal.value,
                                  })),
                                );

                                setSingleSelectDictionaryList(
                                  gdl.map((gdlVal) => ({
                                    id: gdlVal.id,
                                    value: gdlVal.value,
                                  })),
                                );

                                setDictionaryListTag(
                                  gdl.map((gdlVal) => ({
                                    id: gdlVal.id,
                                    value: gdlVal.value,
                                  })),
                                );

                                setFieldValue(
                                  "dictionary",
                                  gdl.map((gdlVal) => ({
                                    id: gdlVal.id,
                                    qualified: "N",
                                  })),
                                );
                              }}
                            >
                              <Section>
                                <Section>
                                  <Section>
                                    <Section>
                                      <Heading
                                        style={{
                                          textDecoration: "underline",
                                        }}
                                      >
                                        Select
                                      </Heading>
                                    </Section>
                                  </Section>
                                </Section>
                              </Section>
                              {gdl &&
                                gdl.map((gdlVal, gdlIndex) => {
                                  return (
                                    <div
                                      key={`${index}-${gdlIndex}-${gdlVal.id}`}
                                    >
                                      {gdlVal.value}
                                    </div>
                                  );
                                })}
                            </ClickableTile>
                          </Column>
                        );
                      })}
                  </Grid>
                  <br />
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Button type="submit">
                        <FormattedMessage id="next.action.button" />
                      </Button>{" "}
                      <Button
                        onClick={() => handlePreviousStep(values)}
                        kind="tertiary"
                        type="button"
                      >
                        <FormattedMessage id="back.action.button" />
                      </Button>
                    </Column>
                  </Grid>
                </Form>
              );
            }}
          </Formik>
        </>
      ) : (
        <>
          <>
            <Grid fullWidth={true}>
              <Column lg={16} md={8} sm={4}>
                <Section>
                  <Section>
                    <Section>
                      <Heading>
                        <FormattedMessage id="process.testAdd.pressNext.selectGroupDictionary" />
                      </Heading>
                    </Section>
                  </Section>
                </Section>
              </Column>
            </Grid>
            <br />
            <Grid fullWidth={true}>
              <Column lg={16} md={8} sm={4}>
                <Button
                  onClick={() => setCurrentStep(currentStep + 1)}
                  type="button"
                >
                  <FormattedMessage id="next.action.button" />
                </Button>
                <Button
                  onClick={() => setCurrentStep(currentStep - 1)}
                  kind="tertiary"
                  type="button"
                >
                  <FormattedMessage id="back.action.button" />
                </Button>
              </Column>
            </Grid>
          </>
        </>
      )}
    </>
  );
};

export const StepSixSelectRangeAgeRangeAndSignificantDigits = ({
  formData,
  handleNextStep,
  handlePreviousStep,
  selectedResultTypeList,
  ageRangeList,
  setAgeRangeList,
  gotSelectedAgeRangeList,
  setGotSelectedAgeRangeList,
  currentStep,
  setCurrentStep,
  ageRangeFields,
  setAgeRangeFields,
  ageRanges,
  setAgeRanges,
  mode,
}) => {
  const handleSubmit = (values) => {
    handleNextStep(values, true);
  };

  useEffect(() => {
    if (mode === "edit" && ageRangeList.length && ageRangeFields.length) {
      setGotSelectedAgeRangeList(
        ageRangeFields.map((_, index) => {
          const current = ageRangeList?.[index];
          return current
            ? { id: current.id, value: current.value }
            : { id: "0", value: "Select Age Range" };
        }),
      );
    }
  }, [mode, ageRangeList, ageRangeFields.length]);

  return (
    <>
      {currentStep === 5 &&
      formData?.resultActive !== false &&
      selectedResultTypeList?.code === "N" ? (
        <>
          <Formik
            initialValues={formData}
            validationSchema={Yup.object().shape({
              resultLimits: Yup.array().of(
                Yup.object().shape({
                  ageRange: Yup.string().required("Age range is required"),
                  // highAgeRange: Yup.string().required(
                  //   "High age range is required",
                  // ),
                  // gender: Yup.boolean().when("lowNormalFemale", {
                  //   is: (val) => val !== undefined,
                  //   then: (schema) => schema.required("Required"),
                  //   otherwise: (schema) => schema.notRequired(),
                  // }),
                  gender: Yup.boolean().oneOf(
                    [true, false],
                    "Gender is required",
                  ),
                  lowNormal: Yup.mixed()
                    .test(
                      "is-valid-number-or-infinity",
                      "Low Normal must be a number or '-Infinity'",
                      (value) => {
                        return (
                          value === "-Infinity" ||
                          value === "Infinity" ||
                          typeof value === "number" ||
                          !isNaN(Number(value))
                        );
                      },
                    )
                    .required("Low Normal is required"),
                  highNormal: Yup.mixed()
                    .test(
                      "is-valid-number-or-infinity",
                      "High Normal must be a equal, higher number then Low Normal or 'Infinity'",
                      (value) =>
                        value === "-Infinity" ||
                        value === "Infinity" ||
                        typeof value === "number" ||
                        !isNaN(Number(value)),
                    )
                    .test(
                      "greater-than-lowNormal",
                      "High Normal must be equal, greater than Low Normal or Infinity",
                      function (value) {
                        const { lowNormal } = this.parent;

                        const numValue = parseFloat(value);
                        const numLow = parseFloat(lowNormal);

                        const isValidNumber = (v) =>
                          v === "Infinity" ||
                          v === "-Infinity" ||
                          typeof v === "number" ||
                          !isNaN(Number(v));

                        if (
                          !isValidNumber(value) ||
                          !isValidNumber(lowNormal)
                        ) {
                          return true;
                        }

                        return (
                          (numValue === Infinity || numValue >= numLow) &&
                          numValue !== -Infinity
                        );
                      },
                    )
                    .required("High Normal is required"),
                  lowNormalFemale: Yup.mixed().when("gender", {
                    is: true,
                    then: Yup.mixed()
                      .test(
                        "is-valid-number-or-infinity",
                        "Low Normal Female must be a number or '-Infinity'",
                        (value) => {
                          return (
                            value === "-Infinity" ||
                            value === "Infinity" ||
                            typeof value === "number" ||
                            !isNaN(Number(value))
                          );
                        },
                      )
                      .required("Low Normal Female is required"),
                    otherwise: Yup.mixed().notRequired(),
                  }),
                  highNormalFemale: Yup.mixed().when("gender", {
                    is: true,
                    then: Yup.mixed()
                      .test(
                        "is-valid-number-or-infinity",
                        "High Normal Female must be equal, higher number then Low Normal or 'Infinity'",
                        (value) =>
                          value === "-Infinity" ||
                          value === "Infinity" ||
                          typeof value === "number" ||
                          !isNaN(Number(value)),
                      )
                      .test(
                        "greater-than-lowNormalFemale",
                        "High Normal Female must be equal, greater than Low Normal Female or Infinity",
                        function (value) {
                          const { lowNormalFemale } = this.parent;

                          const numValue = parseFloat(value);
                          const numLow = parseFloat(lowNormalFemale);

                          const isValidNumber = (v) =>
                            v === "Infinity" ||
                            v === "-Infinity" ||
                            typeof v === "number" ||
                            !isNaN(Number(v));

                          if (
                            !isValidNumber(value) ||
                            !isValidNumber(lowNormalFemale)
                          ) {
                            return true;
                          }

                          return (
                            (numValue === Infinity || numValue >= numLow) &&
                            numValue !== -Infinity
                          );
                        },
                      )
                      .required("High Normal Female is required"),
                    otherwise: Yup.mixed().notRequired(),
                  }),
                  // lowCritical: Yup.number()
                  //   .min(0)
                  //   .max(100)
                  //   .required("Required")
                  //   .test(
                  //     "lowCritical-range",
                  //     "Low critical must be between lowValid and lowNormal",
                  //     function (value) {
                  //       const { lowValid, lowNormal } = this.parent;
                  //       if (
                  //         value == null ||
                  //         lowValid == null ||
                  //         lowNormal == null
                  //       )
                  //         return true;
                  //       return value >= lowValid && value <= lowNormal;
                  //     },
                  //   ),
                  // highCritical: Yup.number()
                  //   .min(0)
                  //   .max(100)
                  //   .required("Required")
                  //   .test(
                  //     "highCritical-range",
                  //     "High critical must be between highNormal and highValid",
                  //     function (value) {
                  //       const { highValid, highNormal } = this.parent;
                  //       if (
                  //         value == null ||
                  //         highValid == null ||
                  //         highNormal == null
                  //       )
                  //         return true;
                  //       return value >= highNormal && value <= highValid;
                  //     },
                  //   ),
                }),
              ),
              lowReportingRange: Yup.mixed().test(
                "is-valid-number-or-infinity",
                "Low Reporting Range must be a number or 'Infinity'",
                (value) =>
                  value === "-Infinity" ||
                  value === "Infinity" ||
                  typeof value === "number" ||
                  !isNaN(Number(value)),
              ),
              // .min(0, "Minimum value is 0")
              // .max(100, "Maximum value is 100")
              // .required("Required"),

              highReportingRange: Yup.mixed()
                .test(
                  "is-valid-number-or-infinity",
                  "High Reporting Range must be a number or 'Infinity'",
                  (value) =>
                    value === "-Infinity" ||
                    value === "Infinity" ||
                    typeof value === "number" ||
                    !isNaN(Number(value)),
                )
                .test(
                  "greater-than-lowReportingRange",
                  "Must be greater or equal to lower reporting range",
                  function (value) {
                    const { lowReportingRange } = this.parent;
                    const high = parseFloat(value);
                    const low = parseFloat(lowReportingRange);

                    if (isNaN(high) || isNaN(low)) return true;
                    return high >= low;
                  },
                ),
              // .max(100, "Maximum value is 100")
              // .required("Required"),

              lowValid: Yup.mixed()
                .test(
                  "is-valid-number-or-infinity",
                  "Low Valid must be a number or 'Infinity'",
                  (value) =>
                    value === "-Infinity" ||
                    value === "Infinity" ||
                    typeof value === "number" ||
                    !isNaN(Number(value)),
                )
                .test(
                  "less-than-lowNormals",
                  "Low Valid must be less than Low Normal and Low Normal Female",
                  function (value) {
                    const { resultLimits } = this.parent;
                    const lowValid = parseFloat(value);

                    if (
                      !resultLimits ||
                      resultLimits.length === 0 ||
                      // isNaN(lowValid)
                      !Number.isFinite(lowValid)
                    ) {
                      return true;
                    }
                    const lowNormalRaw = resultLimits[0]?.lowNormal;
                    const lowNormalFemaleRaw = resultLimits[0]?.lowNormalFemale;

                    const lowNormal = Number.isFinite(parseFloat(lowNormalRaw))
                      ? parseFloat(lowNormalRaw)
                      : NaN;

                    const lowNormalFemale = Number.isFinite(
                      parseFloat(lowNormalFemaleRaw),
                    )
                      ? parseFloat(lowNormalFemaleRaw)
                      : NaN;

                    const validAgainstLowNormal =
                      isNaN(lowNormal) || lowValid < lowNormal;

                    const validAgainstLowNormalFemale =
                      isNaN(lowNormalFemale) || lowValid < lowNormalFemale;

                    return validAgainstLowNormal && validAgainstLowNormalFemale;
                  },
                ),
              // .min(0, "Minimum value is 0")
              // .max(100, "Maximum value is 100")
              // .required("Required"),

              highValid: Yup.mixed()
                .test(
                  "is-valid-number-or-infinity",
                  "High Valid must be a number or 'Infinity'",
                  (value) =>
                    value === "-Infinity" ||
                    value === "Infinity" ||
                    typeof value === "number" ||
                    !isNaN(Number(value)),
                )
                .test(
                  "greater-than-highNormals",
                  "High Valid must be greater than High Normal and High Normal Female",
                  function (value) {
                    const { resultLimits } = this.parent;
                    const highValid = parseFloat(value);

                    if (
                      !resultLimits ||
                      resultLimits.length === 0 ||
                      // isNaN(highValid)
                      !Number.isFinite(highValid)
                    ) {
                      return true;
                    }

                    const highNormalRaw = resultLimits[0]?.highNormal;
                    const highNormalFemaleRaw =
                      resultLimits[0]?.highNormalFemale;

                    const highNormal = Number.isFinite(
                      parseFloat(highNormalRaw),
                    )
                      ? parseFloat(highNormalRaw)
                      : NaN;

                    const highNormalFemale = Number.isFinite(
                      parseFloat(highNormalFemaleRaw),
                    )
                      ? parseFloat(highNormalFemaleRaw)
                      : NaN;

                    const validAgainstHighNormal =
                      isNaN(highNormal) || highValid > highNormal;

                    const validAgainstHighNormalFemale =
                      isNaN(highNormalFemale) || highValid > highNormalFemale;

                    return (
                      validAgainstHighNormal && validAgainstHighNormalFemale
                    );
                  },
                ),
              // .max(100, "Maximum value is 100")
              // .required("Required"),

              lowCritical: Yup.mixed()
                .test(
                  "is-valid-number-or-infinity",
                  "Low Critical must be a number or 'Infinity'",
                  (value) =>
                    value === "-Infinity" ||
                    value === "Infinity" ||
                    typeof value === "number" ||
                    !isNaN(Number(value)),
                )
                .test(
                  "lowCritical-between-valid-and-normal",
                  "Low critical must be between lowValid and lowNormal",
                  function (value) {
                    const { lowValid, resultLimits } = this.parent;
                    const lowCritical = parseFloat(value);
                    const valid = parseFloat(lowValid);
                    const lowNormal =
                      resultLimits && resultLimits.length > 0
                        ? parseFloat(resultLimits[0].lowNormal)
                        : NaN;

                    if ([lowCritical, valid, lowNormal].some(isNaN))
                      return true;
                    return lowCritical >= valid && lowCritical <= lowNormal;
                  },
                ),

              highCritical: Yup.mixed()
                .test(
                  "is-valid-number-or-infinity",
                  "High Critical must be a number or 'Infinity'",
                  (value) =>
                    value === "-Infinity" ||
                    value === "Infinity" ||
                    typeof value === "number" ||
                    !isNaN(Number(value)),
                )
                .test(
                  "highCritical-between-normal-and-valid",
                  "High critical must be between highNormal and highValid",
                  function (value) {
                    const { highValid, resultLimits } = this.parent;
                    const highCritical = parseFloat(value);
                    const valid = parseFloat(highValid);
                    const highNormal =
                      resultLimits && resultLimits.length > 0
                        ? parseFloat(resultLimits[0].highNormal)
                        : NaN;

                    if ([highCritical, valid, highNormal].some(isNaN))
                      return true;
                    return highCritical >= highNormal && highCritical <= valid;
                  },
                ),

              significantDigits: Yup.number().min(0).max(4),
              // .required("Required"),
            })}
            enableReinitialize={true}
            validateOnChange={true}
            validateOnBlur={true}
            onSubmit={(values, actions) => {
              const processedLimits = (values.resultLimits || []).map(
                (limit, index) => {
                  const raw = parseFloat(ageRanges[index]?.raw || "Infinity");
                  const unit = ageRanges[index]?.unit || "Y";
                  const multiplier = unit === "Y" ? 365 : unit === "M" ? 30 : 1;

                  return {
                    ...limit,
                    highAgeRange: String(raw * multiplier),
                  };
                },
              );

              const payload = {
                ...values,
                resultLimits: processedLimits,
              };
              handleSubmit(payload);
              actions.setSubmitting(false);
            }}
          >
            {({
              values,
              handleChange,
              handleBlur,
              touched,
              errors,
              setFieldValue,
            }) => {
              const handleAddAgeRangeFillUp = (index, currentLimits) => {
                setAgeRangeFields((prev) => {
                  if (index === prev.length - 1) {
                    return [...prev, prev.length];
                  }
                  return prev;
                });

                const prevLimit = currentLimits?.[index];
                const nextLowAge = prevLimit?.highAgeRange || "0";

                const newLimit = {
                  ageRange: String(nextLowAge),
                  highAgeRange: "Infinity",
                  gender: false,
                  lowNormal: "-Infinity",
                  highNormal: "Infinity",
                  lowNormalFemale: "-Infinity",
                  highNormalFemale: "Infinity",
                };

                const updatedLimits = [...(currentLimits || []), newLimit];
                setFieldValue("resultLimits", updatedLimits);
                setAgeRanges((prev) => {
                  const unit = prev[index]?.unit || "Y";
                  return [...prev, { raw: 0, unit: unit }];
                });
              };

              const handleRemoveAgeRangeFillUp = (indexToRemove) => {
                setAgeRangeFields((prev) =>
                  prev.filter((_, i) => i !== indexToRemove),
                );

                const updatedLimits = (values.resultLimits || []).filter(
                  (_, index) => index !== indexToRemove,
                );
                setFieldValue("resultLimits", updatedLimits);

                setAgeRanges((prev) =>
                  prev.filter((_, i) => i !== indexToRemove),
                );
              };

              const handleRangeChange = (index, field, value) => {
                setFieldValue(`resultLimits[${index}].${field}`, value);
              };

              return (
                <Form>
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Section>
                        <Section>
                          <Section>
                            <Heading>
                              <FormattedMessage id="label.button.range" />
                            </Heading>
                          </Section>
                        </Section>
                      </Section>
                    </Column>
                  </Grid>
                  <br />
                  <hr />
                  <br />
                  <Grid fullWidth={true} className="gridBoundary">
                    <Column lg={16} md={8} sm={4}>
                      <FormattedMessage id="field.ageRange" />
                      <hr />
                    </Column>
                    {ageRangeFields.map((_, index) => {
                      return (
                        <React.Fragment key={index}>
                          <Column
                            key={index}
                            lg={4}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <Checkbox
                              id={`gender-${index}`}
                              name={`resultLimits[${index}].gender`}
                              labelText={
                                <FormattedMessage id="label.sex.dependent" />
                              }
                              checked={
                                values.resultLimits?.[index]?.gender || false
                              }
                              onChange={(e) => {
                                if (!values.resultLimits?.[index]) {
                                  const updatedLimits = [
                                    ...(values.resultLimits || []),
                                  ];
                                  updatedLimits[index] = { gender: false };
                                  setFieldValue("resultLimits", updatedLimits);
                                }
                                handleRangeChange(
                                  index,
                                  "gender",
                                  e.target.checked,
                                );
                              }}
                            />
                          </Column>
                          <Column
                            key={index}
                            lg={4}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <RadioButtonGroup
                              id={`fieldAgeRangeRadioGroup-${index}`}
                              name={`resultLimits[${index}].unit`}
                              // defaultSelected={
                              //   `${ageRanges?.[index]?.unit}-${index}` ||
                              //   `Y-${index}`
                              // }
                              // value={String(
                              //   ageRanges?.[index]?.unit || `Y-${index}`,
                              // )}
                              value={ageRanges?.[index]?.unit || "Y"}
                              onChange={(val) => {
                                setAgeRanges((prev) => {
                                  const updated = [...prev];
                                  updated[index] = {
                                    ...updated[index],
                                    unit: val,
                                  };
                                  return updated;
                                });
                              }}
                              required
                            >
                              <RadioButton
                                labelText={"Y"}
                                value={"Y"}
                                id={`Y-${index}`}
                              />
                              <RadioButton
                                labelText={"M"}
                                value={"M"}
                                id={`M-${index}`}
                              />
                              <RadioButton
                                labelText={"D"}
                                value={"D"}
                                id={`D-${index}`}
                              />
                            </RadioButtonGroup>
                          </Column>
                          <Column
                            key={index}
                            lg={4}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <TextInput
                              id={`resultLimits[${index}].ageRange`}
                              name={`resultLimits[${index}].ageRange`}
                              onBlur={handleBlur}
                              label="Age Range (Low)"
                              size={"md"}
                              // min={0}
                              // max={1000}
                              // step={1}
                              value={values.resultLimits?.[index]?.ageRange}
                              disabled
                              invalid={
                                touched?.resultLimits?.[index]?.ageRange &&
                                !!errors?.resultLimits?.[index]?.ageRange
                              }
                              invalidText={
                                touched?.resultLimits?.[index]?.ageRange &&
                                errors?.resultLimits?.[index]?.ageRange
                              }
                              // onChange={(_, { value }) =>
                              //   handleRangeChange(index, "ageRange", value)
                              // }
                            />
                          </Column>
                          <Column
                            key={index}
                            lg={4}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <TextInput
                              id={`resultLimits[${index}].highAgeRange`}
                              name={`resultLimits[${index}].highAgeRange`}
                              onBlur={handleBlur}
                              label="Age Range (High)"
                              size={"md"}
                              // min={0}
                              // max={1000}
                              // step={1}
                              value={values.resultLimits?.[index]?.highAgeRange}
                              // required
                              // value={String(ageRanges[index]?.raw) || "0"}
                              invalid={
                                touched?.resultLimits?.[index]?.highAgeRange &&
                                !!errors?.resultLimits?.[index]?.highAgeRange
                              }
                              invalidText={
                                touched?.resultLimits?.[index]?.highAgeRange &&
                                errors?.resultLimits?.[index]?.highAgeRange
                              }
                              onChange={(e) => {
                                const val = e.target.value;
                                setAgeRanges((prev) => {
                                  const updated = [...prev];
                                  updated[index] = {
                                    ...updated[index],
                                    raw: val,
                                  };
                                  return updated;
                                });
                                handleRangeChange(index, "highAgeRange", val);
                              }}
                            />
                          </Column>
                          <Column
                            key={index}
                            lg={4}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <Select
                              onBlur={handleBlur}
                              id={`resultLimits[${index}].ageRangeChange`}
                              name={`resultLimits[${index}].ageRangeChange`}
                              labelText=""
                              hideLabel
                              size={"md"}
                              // value={ageRangeList?.[index]?.id || "0"}
                              value={
                                gotSelectedAgeRangeList?.[index]?.id || "0"
                              }
                              onChange={(e) => {
                                // setFieldValue(
                                //   `resultLimits[${index}].ageRange`,
                                //   e.target.value,
                                // );
                                const selectedAge = ageRangeList.find(
                                  (a) => a.id === e.target.value,
                                );
                                if (selectedAge) {
                                  setGotSelectedAgeRangeList((prev) => {
                                    const updated = [...prev];
                                    updated[index] = selectedAge;
                                    return updated;
                                  });
                                }
                              }}
                              // disabled
                              invalid={
                                touched?.resultLimits?.[index]?.ageRange &&
                                !!errors?.resultLimits?.[index]?.ageRange
                              }
                              invalidText={
                                touched?.resultLimits?.[index]?.ageRange &&
                                errors?.resultLimits?.[index]?.ageRange
                              }
                            >
                              {mode !== "edit" && (
                                <SelectItem
                                  value={"0"}
                                  text={`Select Age Range`}
                                />
                              )}
                              {ageRangeList
                                .filter(
                                  (age) =>
                                    !gotSelectedAgeRangeList.some(
                                      (a, i) => i !== index && a?.id === age.id,
                                    ),
                                )
                                .map((age) => (
                                  <SelectItem
                                    key={age.id}
                                    value={age.id}
                                    text={`${age.value}`}
                                  />
                                ))}
                            </Select>
                          </Column>
                          <Column
                            key={index}
                            lg={8}
                            md={4}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <FormattedMessage id="field.normalRange" />{" "}
                            {values.resultLimits?.[index]?.gender ? (
                              <>
                                <FormattedMessage id="patient.male" />
                              </>
                            ) : (
                              <></>
                            )}
                            <hr />
                            <div style={{ display: "flex", gap: "4px" }}>
                              <TextInput
                                id={`resultLimits[${index}].lowNormal`}
                                name={`resultLimits[${index}].lowNormal`}
                                onBlur={handleBlur}
                                label="Lower Range"
                                size={"md"}
                                // min={0}
                                // max={1000}
                                // step={1}
                                value={values.resultLimits?.[index]?.lowNormal}
                                invalid={
                                  touched?.resultLimits?.[index]?.lowNormal &&
                                  !!errors?.resultLimits?.[index]?.lowNormal
                                }
                                invalidText={
                                  touched?.resultLimits?.[index]?.lowNormal &&
                                  errors?.resultLimits?.[index]?.lowNormal
                                }
                                onChange={(e) =>
                                  handleRangeChange(
                                    index,
                                    "lowNormal",
                                    e.target.value,
                                  )
                                }
                              />
                              <TextInput
                                id={`resultLimits[${index}].highNormal`}
                                name={`resultLimits[${index}].highNormal`}
                                onBlur={handleBlur}
                                label="Higher Range"
                                size={"md"}
                                // min={0}
                                // max={1000}
                                // step={1}
                                value={values.resultLimits?.[index]?.highNormal}
                                invalid={
                                  touched?.resultLimits?.[index]?.highNormal &&
                                  !!errors?.resultLimits?.[index]?.highNormal
                                }
                                invalidText={
                                  touched?.resultLimits?.[index]?.highNormal &&
                                  errors?.resultLimits?.[index]?.highNormal
                                }
                                onChange={(e) =>
                                  handleRangeChange(
                                    index,
                                    "highNormal",
                                    e.target.value,
                                  )
                                }
                              />
                            </div>
                          </Column>
                          {values.resultLimits?.[index]?.gender ? (
                            <>
                              <Column
                                key={index}
                                lg={8}
                                md={4}
                                sm={4}
                                style={{ marginTop: "1rem" }}
                              >
                                <FormattedMessage id="field.normalRange" />{" "}
                                <FormattedMessage id="patient.female" />
                                <hr />
                                <div style={{ display: "flex", gap: "4px" }}>
                                  <TextInput
                                    id={`resultLimits[${index}].lowNormalFemale`}
                                    name={`resultLimits[${index}].lowNormalFemale`}
                                    onBlur={handleBlur}
                                    label="Lower Range"
                                    size={"md"}
                                    // min={0}
                                    // max={1000}
                                    // step={1}
                                    value={
                                      values.resultLimits?.[index]
                                        ?.lowNormalFemale
                                    }
                                    invalid={
                                      touched?.resultLimits?.[index]
                                        ?.lowNormalFemale &&
                                      !!errors?.resultLimits?.[index]
                                        ?.lowNormalFemale
                                    }
                                    invalidText={
                                      touched?.resultLimits?.[index]
                                        ?.lowNormalFemale &&
                                      errors?.resultLimits?.[index]
                                        ?.lowNormalFemale
                                    }
                                    onChange={(e) =>
                                      handleRangeChange(
                                        index,
                                        "lowNormalFemale",
                                        e.target.value,
                                      )
                                    }
                                  />
                                  <TextInput
                                    id={`resultLimits[${index}].highNormalFemale`}
                                    name={`resultLimits[${index}].highNormalFemale`}
                                    onBlur={handleBlur}
                                    label="Higher Range"
                                    size={"md"}
                                    // min={0}
                                    // max={1000}
                                    // step={1}
                                    value={
                                      values.resultLimits?.[index]
                                        ?.highNormalFemale
                                    }
                                    invalid={
                                      touched?.resultLimits?.[index]
                                        ?.highNormalFemale &&
                                      !!errors?.resultLimits?.[index]
                                        ?.highNormalFemale
                                    }
                                    invalidText={
                                      touched?.resultLimits?.[index]
                                        ?.highNormalFemale &&
                                      errors?.resultLimits?.[index]
                                        ?.highNormalFemale
                                    }
                                    onChange={(e) =>
                                      handleRangeChange(
                                        index,
                                        "highNormalFemale",
                                        e.target.value,
                                      )
                                    }
                                  />
                                </div>
                              </Column>
                            </>
                          ) : (
                            <></>
                          )}
                          {ageRangeFields.length > 1 ? (
                            <Column
                              key={index}
                              lg={16}
                              md={8}
                              sm={4}
                              style={{ marginTop: "1rem" }}
                            >
                              <div
                                key={`remove-age-range-fill-up-${index}`}
                                style={{
                                  display: "flex",
                                  justifyContent: "flex-end",
                                }}
                              >
                                <Button
                                  id={`remove-age-range-fill-up-${index}`}
                                  name={`remove-age-range-fill-up-${index}`}
                                  kind="danger"
                                  type="button"
                                  onClick={() =>
                                    handleRemoveAgeRangeFillUp(index)
                                  }
                                >
                                  Remove
                                </Button>
                              </div>
                            </Column>
                          ) : (
                            <></>
                          )}
                          <Column
                            key={index}
                            lg={16}
                            md={8}
                            sm={4}
                            style={{ marginTop: "1rem" }}
                          >
                            <Button
                              id={`add-age-range-fill-up-${index}`}
                              name={`add-age-range-fill-up-${index}`}
                              kind="secondary"
                              type="button"
                              disabled={
                                index !== ageRangeFields.length - 1 ||
                                ageRangeFields.length >= ageRangeList.length
                              }
                              onClick={() =>
                                handleAddAgeRangeFillUp(
                                  index,
                                  values.resultLimits,
                                )
                              }
                            >
                              <FormattedMessage id="add.age.range" />
                            </Button>
                          </Column>
                        </React.Fragment>
                      );
                    })}
                  </Grid>
                  <br />
                  <hr />
                  <Grid fullWidth={true}>
                    <Column lg={8} md={4} sm={4} style={{ marginTop: "1rem" }}>
                      <FormattedMessage id="label.reporting.range" />
                      <hr />
                      <div style={{ display: "flex", gap: "4px" }}>
                        <TextInput
                          id={`lowReportingRange`}
                          name={`lowReportingRange`}
                          onBlur={handleBlur}
                          label="Lower Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.lowReportingRange}
                          invalid={
                            touched?.lowReportingRange &&
                            !!errors?.lowReportingRange
                          }
                          invalidText={
                            touched?.lowReportingRange &&
                            errors?.lowReportingRange
                          }
                          onChange={(e) =>
                            setFieldValue("lowReportingRange", e.target.value)
                          }
                        />
                        <TextInput
                          id={`highReportingRange`}
                          name={`highReportingRange`}
                          onBlur={handleBlur}
                          label="Higher Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.highReportingRange}
                          invalid={
                            touched?.highReportingRange &&
                            !!errors?.highReportingRange
                          }
                          invalidText={
                            touched?.highReportingRange &&
                            errors?.highReportingRange
                          }
                          onChange={(e) =>
                            setFieldValue("highReportingRange", e.target.value)
                          }
                        />
                      </div>
                    </Column>
                    <Column lg={8} md={4} sm={4} style={{ marginTop: "1rem" }}>
                      <FormattedMessage id="field.validRange" />
                      <hr />
                      <div style={{ display: "flex", gap: "4px" }}>
                        <TextInput
                          id={`lowValid`}
                          name={`lowValid`}
                          onBlur={handleBlur}
                          label="Lower Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.lowValid}
                          invalid={touched?.lowValid && !!errors?.lowValid}
                          invalidText={touched?.lowValid && errors?.lowValid}
                          onChange={(e) =>
                            setFieldValue("lowValid", e.target.value)
                          }
                        />
                        <TextInput
                          id={`highValid`}
                          name={`highValid`}
                          onBlur={handleBlur}
                          label="Higher Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.highValid}
                          invalid={touched?.highValid && !!errors?.highValid}
                          invalidText={touched?.highValid && errors?.highValid}
                          onChange={(e) =>
                            setFieldValue("highValid", e.target.value)
                          }
                        />
                      </div>
                    </Column>
                    <Column lg={8} md={4} sm={4} style={{ marginTop: "1rem" }}>
                      <FormattedMessage id="label.critical.range" />
                      <hr />
                      <div style={{ display: "flex", gap: "4px" }}>
                        <TextInput
                          id={`lowCritical`}
                          name={`lowCritical`}
                          onBlur={handleBlur}
                          label="Lower Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.lowCritical}
                          invalid={
                            touched?.lowCritical && !!errors?.lowCritical
                          }
                          invalidText={
                            touched?.lowCritical && errors?.lowCritical
                          }
                          onChange={(e) =>
                            setFieldValue("lowCritical", e.target.value)
                          }
                        />
                        <TextInput
                          id={`highCritical`}
                          name={`highCritical`}
                          onBlur={handleBlur}
                          label="Higher Range"
                          size={"md"}
                          // min={0}
                          // max={1000}
                          // step={1}
                          value={values.highCritical}
                          invalid={
                            touched?.highCritical && !!errors?.highCritical
                          }
                          invalidText={
                            touched?.highCritical && errors?.highCritical
                          }
                          onChange={(e) =>
                            setFieldValue("highCritical", e.target.value)
                          }
                        />
                      </div>
                    </Column>
                  </Grid>
                  <br />
                  <hr />
                  <br />
                  <FlexGrid fullWidth={true}>
                    <Row>
                      <Column lg={4} md={4} sm={4}>
                        <Section>
                          <Section>
                            <Section>
                              <Heading>
                                <FormattedMessage id="field.significantDigits" />
                                {" : "}
                              </Heading>
                            </Section>
                          </Section>
                        </Section>
                      </Column>
                      <Column lg={4} md={4} sm={4}>
                        <NumberInput
                          id={"significant_digits_num_input"}
                          name={"significantDigits"}
                          max={4}
                          min={0}
                          size={"md"}
                          step={1}
                          invalid={
                            touched.significantDigits &&
                            !!errors.significantDigits
                          }
                          invalidText={
                            touched.significantDigits &&
                            errors.significantDigits
                          }
                          onBlur={handleBlur}
                          onChange={(_, { value }) =>
                            setFieldValue("significantDigits", value)
                          }
                          value={values.significantDigits || 0}
                        />
                      </Column>
                    </Row>
                  </FlexGrid>
                  <br />
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Button type="submit">
                        <FormattedMessage id="next.action.button" />
                      </Button>{" "}
                      <Button
                        onClick={() => handlePreviousStep(values)}
                        kind="tertiary"
                        type="button"
                      >
                        <FormattedMessage id="back.action.button" />
                      </Button>
                    </Column>
                  </Grid>
                </Form>
              );
            }}
          </Formik>
        </>
      ) : (
        <>
          <Grid fullWidth={true}>
            <Column lg={16} md={8} sm={4}>
              <Section>
                <Section>
                  <Section>
                    <Heading>
                      <FormattedMessage id="process.testAdd.pressNext.ageRangeSelectiong" />
                    </Heading>
                  </Section>
                </Section>
              </Section>
            </Column>
          </Grid>
          <br />
          <Grid fullWidth={true}>
            <Column lg={16} md={8} sm={4}>
              <Button
                onClick={() => setCurrentStep(currentStep + 1)}
                type="button"
              >
                <FormattedMessage id="next.action.button" />
              </Button>
              <Button
                onClick={() => setCurrentStep(currentStep - 1)}
                kind="tertiary"
                type="button"
              >
                <FormattedMessage id="back.action.button" />
              </Button>
            </Column>
          </Grid>
        </>
      )}
    </>
  );
};

export const StepSevenFinalDisplayAndSaveConfirmation = ({
  formData,
  resultTypeCodes = [],
  handlePreviousStep,
  handleNextStep,
  panelListTag,
  selectedLabUnitList,
  selectedUomList,
  selectedResultTypeList,
  selectedSampleTypeList,
  selectedSampleTypeResp,
  currentStep,
  setCurrentStep,
}) => {
  const handleSubmit = (values) => {
    handleNextStep(values, false);
  };
  return (
    <>
      {currentStep === 7 - 1 ? (
        <>
          <Formik
            initialValues={formData}
            enableReinitialize={true}
            validateOnChange={true}
            validateOnBlur={true}
            onSubmit={(values, actions) => {
              handleSubmit(values);
              actions.setSubmitting(false);
            }}
          >
            {({
              values,
              handleChange,
              handleBlur,
              touched,
              errors,
              setFieldValue,
            }) => {
              return (
                <Form>
                  <TestReviewSummary
                    values={values}
                    panelListTag={panelListTag}
                    selectedLabUnitList={selectedLabUnitList}
                    selectedUomList={selectedUomList}
                    selectedResultTypeList={selectedResultTypeList}
                    resultTypeCodes={resultTypeCodes}
                    selectedSampleTypeList={selectedSampleTypeList}
                    selectedSampleTypeResp={selectedSampleTypeResp}
                  />
                  <br />
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Button type="submit">
                        <FormattedMessage id="accept.action.button" />
                      </Button>{" "}
                      <Button
                        onClick={() => handlePreviousStep(values)}
                        kind="tertiary"
                        type="button"
                      >
                        <FormattedMessage id="back.action.button" />
                      </Button>
                    </Column>
                  </Grid>
                </Form>
              );
            }}
          </Formik>
        </>
      ) : (
        <></>
      )}
    </>
  );
};
