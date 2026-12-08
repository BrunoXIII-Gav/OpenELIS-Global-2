import { getAdditionalFieldOptions } from "../utils/additionalFieldOptions";
import {
  buildSampleConditionContext,
  getSampleFieldValue,
  isSampleAdditionalFieldVisible,
  isSampleAdditionalFieldRequired,
} from "../utils/sampleFieldRules";
import HistoricalUserSelectItem from "../common/HistoricalUserSelectItem";
import React, { useContext, useEffect, useRef, useState } from "react";
import {
  Button,
  FormGroup,
  Link,
  Row,
  Stack,
  DataTable,
  TableContainer,
  Table,
  TableHead,
  TableRow,
  TableHeader,
  TableBody,
  TableCell,
  Pagination,
  Column,
  TextArea,
  TextInput,
  Checkbox,
  Select,
  SelectItem,
} from "@carbon/react";
import { Add } from "@carbon/react/icons";
import { getFromOpenElisServer } from "../utils/Utils";
import SampleType from "../addOrder/SampleType";
import { FormattedMessage, useIntl } from "react-intl";
import { ConfigurationContext } from "../layout/Layout";
import {
  OrderCurrentTestsHeaders,
  OrderPossibleTestsHeaders,
} from "../data/orderCurrentTestsHeaders";
const EditSample = (props) => {
  const {
    samples,
    setSamples,
    orderFormValues,
    setOrderFormValues,
    error,
    hideExistingSamplesSections = false,
  } = props;
  const componentMounted = useRef(false);
  const intl = useIntl();
  const { configurationProperties } = useContext(ConfigurationContext);
  const [elementsCounter, setElementsCounter] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(5);
  const [page2, setPage2] = useState(1);
  const [pageSize2, setPageSize2] = useState(5);
  const [rejectSampleReasons, setRejectSampleReasons] = useState([]);
  const [uomList, setUomList] = useState([]);
  const [uomAssignmentsBySampleType, setUomAssignmentsBySampleType] = useState(
    {},
  );
  const isFrenchLocale =
    configurationProperties?.DEFAULT_DATE_LOCALE === "fr-FR";
  const handleAddNewSample = () => {
    let updateSamples = [...samples];
    let count = elementsCounter + 1;
    updateSamples.push({
      index: count,
      sampleRejected: false,
      rejectionReason: "",
      requestReferralEnabled: false,
      referralItems: [],
      sampleTypeId: "",
      sampleXML: null,
      panels: [],
      tests: [],
    });
    setSamples(updateSamples);
    setElementsCounter(count);
  };
  const normalizeCollectionDate = (collectionDate) => {
    if (!collectionDate) {
      return "";
    }
    const shortYearDate = collectionDate.match(/^(\d{2})\/(\d{2})\/(\d{2})$/);
    if (shortYearDate) {
      return `${shortYearDate[1]}/${shortYearDate[2]}/20${shortYearDate[3]}`;
    }
    return collectionDate;
  };
  const normalizeCollectionTime = (collectionTime) => {
    if (!collectionTime) {
      return "";
    }
    const match = collectionTime.match(/^(\d{2}:\d{2})/);
    return match ? match[1] : collectionTime;
  };
  const buildRowId = (test) =>
    `${test.sampleItemId || "no-item"}-${test.testId || "no-test"}-${test.analysisId || "no-analysis"}`;
  const formatTestsObject = (tests) =>
    tests.map((test) => ({
      ...test,
      id: buildRowId(test),
      accessionNumber: test.accessionNumber || "",
      sampleType: test.sampleType || "",
      sampleTypeId: test.sampleTypeId || "",
      collectionDate: normalizeCollectionDate(test.collectionDate),
      collectionTime: normalizeCollectionTime(test.collectionTime),
      quantity: test.quantity || "",
      unitOfMeasureId: test.unitOfMeasureId || "",
      collector: test.collector || "",
    }));
  const toIsoDateValue = (displayDate) => {
    if (!displayDate) {
      return "";
    }
    if (/^\d{4}-\d{2}-\d{2}$/.test(displayDate)) {
      return displayDate;
    }
    const parts = displayDate.split("/");
    if (parts.length !== 3) {
      return "";
    }
    let year = parts[2];
    if (year.length === 2) {
      year = `20${year}`;
    }
    const first = parts[0];
    const second = parts[1];
    let month = isFrenchLocale ? second : first;
    let day = isFrenchLocale ? first : second;

    // Handle legacy values that may not match the configured locale.
    if (Number(month) > 12 && Number(day) <= 12) {
      const swap = month;
      month = day;
      day = swap;
    }
    if (
      !year ||
      !month ||
      !day ||
      Number.isNaN(Number(month)) ||
      Number.isNaN(Number(day))
    ) {
      return "";
    }
    return `${year.padStart(4, "0")}-${month.padStart(2, "0")}-${day.padStart(2, "0")}`;
  };
  const toDisplayDateValue = (isoDate) => {
    if (!isoDate) {
      return "";
    }
    const [year, month, day] = isoDate.split("-");
    if (!year || !month || !day) {
      return "";
    }
    return isFrenchLocale
      ? `${day}/${month}/${year}`
      : `${month}/${day}/${year}`;
  };
  const isSameRow = (test, rowId) => String(buildRowId(test)) === String(rowId);
  const updateExistingTestField = (rowId, fieldName, value) => {
    const updatedTests = (orderFormValues.existingTests || []).map((test) => {
      if (isSameRow(test, rowId)) {
        return {
          ...test,
          [fieldName]: value,
          sampleItemChanged: true,
        };
      }
      return test;
    });
    setOrderFormValues({
      ...orderFormValues,
      existingTests: updatedTests,
    });
  };
  const getExistingSamplesForAdditionalFields = () => {
    const samplesBySampleItemId = new Map();
    (orderFormValues.existingTests || []).forEach((test) => {
      if (!test?.sampleItemId) {
        return;
      }
      const additionalFields = Array.isArray(test.additionalFields)
        ? [...test.additionalFields].sort(
            (a, b) => (a?.sortOrder || 0) - (b?.sortOrder || 0),
          )
        : [];
      const additionalFieldValues = test.additionalFieldValues || {};
      const current = samplesBySampleItemId.get(test.sampleItemId);
      if (!current) {
        samplesBySampleItemId.set(test.sampleItemId, {
          sampleItemId: test.sampleItemId,
          accessionNumber: test.accessionNumber || "",
          sampleType: test.sampleType || "",
          additionalFields,
          additionalFieldValues: {
            ...additionalFieldValues,
          },
        });
        return;
      }
      if (!current.accessionNumber && test.accessionNumber) {
        current.accessionNumber = test.accessionNumber;
      }
      if (!current.sampleType && test.sampleType) {
        current.sampleType = test.sampleType;
      }
      if (
        (!current.additionalFields || current.additionalFields.length === 0) &&
        additionalFields.length > 0
      ) {
        current.additionalFields = additionalFields;
      }
      if (Object.keys(additionalFieldValues).length > 0) {
        current.additionalFieldValues = {
          ...current.additionalFieldValues,
          ...additionalFieldValues,
        };
      }
    });
    return Array.from(samplesBySampleItemId.values()).filter(
      (sample) =>
        Array.isArray(sample.additionalFields) &&
        sample.additionalFields.length > 0,
    );
  };
  const updateExistingSampleAdditionalFields = (sampleItemId, updater) => {
    const updatedTests = (orderFormValues.existingTests || []).map((test) => {
      if (String(test.sampleItemId) !== String(sampleItemId)) {
        return test;
      }
      const currentValues = test.additionalFieldValues || {};
      return {
        ...test,
        additionalFieldValues: updater(currentValues),
        sampleItemChanged: true,
      };
    });
    setOrderFormValues({
      ...orderFormValues,
      existingTests: updatedTests,
    });
  };
  const handleAdditionalFieldValueChange = (sampleItemId, fieldKey, value) => {
    updateExistingSampleAdditionalFields(sampleItemId, (currentValues) => ({
      ...currentValues,
      [fieldKey]: value,
    }));
  };
  const handleAdditionalMultiSelectOption = (
    sampleItemId,
    fieldKey,
    optionKey,
    checked,
  ) => {
    updateExistingSampleAdditionalFields(sampleItemId, (currentValues) => {
      const selectedValues = new Set(
        String(currentValues?.[fieldKey] || "")
          .split(",")
          .map((entry) => entry.trim())
          .filter((entry) => entry !== ""),
      );
      if (checked) {
        selectedValues.add(optionKey);
      } else {
        selectedValues.delete(optionKey);
      }
      return {
        ...currentValues,
        [fieldKey]: Array.from(selectedValues).join(","),
      };
    });
  };
  const renderExistingSampleAdditionalField = (sample, field) => {
    const context = buildSampleConditionContext(
      sample.additionalFields || [],
      sample.additionalFieldValues,
    );
    if (!isSampleAdditionalFieldVisible(field, context)) return null;
    const fieldType = (field.fieldType || "TEXT").toUpperCase();
    const fieldKey = field.fieldKey;
    const value = getSampleFieldValue(field, sample.additionalFieldValues);
    const options = getAdditionalFieldOptions(field, value);
    const required = isSampleAdditionalFieldRequired(field, context);
    const fieldLabel = field.displayName || field.fieldKey;
    const fieldId = `edit_sample_additional_${sample.sampleItemId}_${fieldKey}`;
    if (fieldType === "BOOLEAN") {
      return (
        <Checkbox
          id={fieldId}
          labelText={fieldLabel}
          checked={value === "true"}
          onChange={(event) =>
            handleAdditionalFieldValueChange(
              sample.sampleItemId,
              fieldKey,
              event.target.checked ? "true" : "false",
            )
          }
        />
      );
    }
    if (
      fieldType === "SELECT" ||
      fieldType === "RADIO" ||
      fieldType === "USER"
    ) {
      return (
        <Select
          id={fieldId}
          labelText={fieldLabel}
          value={value}
          required={required}
          onChange={(event) =>
            handleAdditionalFieldValueChange(
              sample.sampleItemId,
              fieldKey,
              event.target.value,
            )
          }
        >
          <SelectItem
            text={intl.formatMessage({
              id: "label.select",
            })}
            value=""
          />
          <HistoricalUserSelectItem
            fieldType={fieldType}
            value={value}
            options={options}
          />
          {options.map((option, optionIndex) => (
            <SelectItem
              key={`edit_sample_additional_option_${fieldKey}_${optionIndex}`}
              text={option.optionLabel}
              value={option.optionKey}
              disabled={option.active === false}
            />
          ))}
        </Select>
      );
    }
    if (fieldType === "MULTISELECT") {
      const selectedValues = new Set(
        value
          .split(",")
          .map((entry) => entry.trim())
          .filter((entry) => entry !== ""),
      );
      return (
        <FormGroup legendText={fieldLabel}>
          {options.map((option, optionIndex) => (
            <Checkbox
              key={`edit_sample_additional_option_${fieldKey}_${optionIndex}`}
              id={`${fieldId}_${optionIndex}`}
              labelText={option.optionLabel}
              checked={selectedValues.has(option.optionKey)}
              disabled={option.active === false}
              onChange={(event) =>
                handleAdditionalMultiSelectOption(
                  sample.sampleItemId,
                  fieldKey,
                  option.optionKey,
                  event.target.checked,
                )
              }
            />
          ))}
        </FormGroup>
      );
    }
    if (fieldType === "TEXTAREA") {
      return (
        <TextArea
          id={fieldId}
          labelText={fieldLabel}
          value={value}
          required={required}
          maxLength={field.maxLength || undefined}
          onChange={(event) =>
            handleAdditionalFieldValueChange(
              sample.sampleItemId,
              fieldKey,
              event.target.value,
            )
          }
        />
      );
    }
    const htmlInputType =
      fieldType === "NUMBER"
        ? "number"
        : fieldType === "DATE"
          ? "date"
          : fieldType === "TIME"
            ? "time"
            : fieldType === "DATETIME"
              ? "datetime-local"
              : "text";
    return (
      <TextInput
        id={fieldId}
        labelText={fieldLabel}
        value={value}
        required={required}
        type={htmlInputType}
        maxLength={field.maxLength || undefined}
        onChange={(event) =>
          handleAdditionalFieldValueChange(
            sample.sampleItemId,
            fieldKey,
            event.target.value,
          )
        }
      />
    );
  };
  const handleChecked = (e, testId) => {
    var tests = [];
    var updatedTests = [];
    if (e.currentTarget.name === "add") {
      tests = orderFormValues.possibleTests;
      updatedTests = tests.map((test) => {
        if (isSameRow(test, testId)) {
          return {
            ...test,
            add: e.currentTarget.checked,
          };
        } else {
          return test;
        }
      });
      setOrderFormValues({
        ...orderFormValues,
        possibleTests: updatedTests,
      });
    } else if (e.currentTarget.name === "removeSample") {
      tests = orderFormValues.existingTests;
      updatedTests = tests.map((test) => {
        if (isSameRow(test, testId)) {
          return {
            ...test,
            removeSample: e.currentTarget.checked,
          };
        }
        {
          return test;
        }
      });
      setOrderFormValues({
        ...orderFormValues,
        existingTests: updatedTests,
      });
    } else if (e.currentTarget.name === "canceled") {
      tests = orderFormValues.existingTests;
      updatedTests = tests.map((test) => {
        if (isSameRow(test, testId)) {
          return {
            ...test,
            canceled: e.currentTarget.checked,
          };
        }
        {
          return test;
        }
      });
      setOrderFormValues({
        ...orderFormValues,
        existingTests: updatedTests,
      });
    }
  };
  const sampleTypeObject = (object) => {
    const updates = {};
    const fields = {
      sampleTypeId: "sampleTypeId",
      sampleRejected: "sampleRejected",
      rejectionReason: "rejectionReason",
      selectedTests: "tests",
      selectedPanels: "panels",
      sampleXML: "sampleXML",
      requestReferralEnabled: "requestReferralEnabled",
      referralItems: "referralItems",
      additionalFields: "additionalFields",
    };
    Object.entries(fields).forEach(([source, target]) => {
      if (Object.prototype.hasOwnProperty.call(object, source)) {
        updates[target] = object[source];
      }
    });
    setSamples((previous) =>
      previous.map((sample, index) =>
        index === object.sampleObjectIndex
          ? {
              ...sample,
              ...updates,
            }
          : sample,
      ),
    );
  };
  const handlePageChange = (pageInfo) => {
    if (page != pageInfo.page) {
      setPage(pageInfo.page);
    }
    if (pageSize != pageInfo.pageSize) {
      setPageSize(pageInfo.pageSize);
    }
  };
  const handlePageChange2 = (pageInfo) => {
    if (page2 != pageInfo.page) {
      setPage2(pageInfo.page);
    }
    if (pageSize2 != pageInfo.pageSize) {
      setPageSize2(pageInfo.pageSize);
    }
  };
  const removeSample = (index) => {
    const sample = samples[index];
    if (sample?.existingSampleItemId) {
      props.onRemoveExistingSample?.(String(sample.existingSampleItemId));
    }
    setSamples((previous) =>
      previous.filter((_, sampleIndex) => sampleIndex !== index),
    );
  };
  const fetchRejectSampleReasons = (res) => {
    if (componentMounted.current) {
      setRejectSampleReasons(Array.isArray(res) ? res : []);
    }
  };
  const fetchUoms = (res) => {
    if (componentMounted.current) {
      if (Array.isArray(res)) {
        setUomList(res);
        return;
      }
      setUomList(
        Array.isArray(res?.existingUomList) ? res.existingUomList : [],
      );
    }
  };
  const getAvailableUomsForSampleType = (sampleTypeId) => {
    const normalizedSampleTypeId = String(sampleTypeId || "");
    const assignedIds =
      uomAssignmentsBySampleType[normalizedSampleTypeId] || [];
    if (!normalizedSampleTypeId || assignedIds.length === 0) {
      return uomList;
    }
    return uomList.filter((uom) => assignedIds.includes(String(uom.id)));
  };
  const handleRemoveSample = (e, sample) => {
    e.preventDefault();
    if (sample.existingSampleItemId) {
      props.onRemoveExistingSample?.(String(sample.existingSampleItemId));
    }
    setSamples((previous) => previous.filter((element) => element !== sample));
  };
  useEffect(() => {
    componentMounted.current = true;
    getFromOpenElisServer(
      "/rest/test-rejection-reasons",
      fetchRejectSampleReasons,
    );
    getFromOpenElisServer("/rest/displayList/UNIT_OF_MEASURE", fetchUoms);
    getFromOpenElisServer("/rest/sample-type-uoms/assignments", (res) => {
      if (componentMounted.current) {
        setUomAssignmentsBySampleType(res || {});
      }
    });
    window.scrollTo(0, 0);
    return () => {
      componentMounted.current = false;
    };
  }, []);
  const renderCell = (cell, row) => {
    var accession = row.cells.find(
      (e) => e.info.header === "accessionNumber",
    ).value;
    if (cell.info.header === "accessionNumber") {
      return <TableCell key={cell.id}>{cell.value}</TableCell>;
    } else if (cell.info.header === "sampleType") {
      return <TableCell key={cell.id}>{cell.value}</TableCell>;
    } else if (cell.info.header === "collectionDate") {
      return (
        <>
          {accession !== "" ? (
            <TableCell key={cell.id}>
              <TextInput
                id={cell.id + cell.info.header}
                type="date"
                labelText=""
                value={toIsoDateValue(cell.value)}
                onChange={(e) =>
                  updateExistingTestField(
                    row.id,
                    "collectionDate",
                    toDisplayDateValue(e.target.value),
                  )
                }
              ></TextInput>
            </TableCell>
          ) : (
            <TableCell key={cell.id}></TableCell>
          )}
        </>
      );
    } else if (cell.info.header === "collectionTime") {
      return (
        <>
          {accession !== "" ? (
            <TableCell key={cell.id}>
              <TextInput
                id={cell.id + cell.info.header}
                type="time"
                labelText=""
                value={normalizeCollectionTime(cell.value)}
                onChange={(e) =>
                  updateExistingTestField(
                    row.id,
                    "collectionTime",
                    e.target.value,
                  )
                }
              ></TextInput>
            </TableCell>
          ) : (
            <TableCell key={cell.id}></TableCell>
          )}
        </>
      );
    } else if (cell.info.header === "quantity") {
      return (
        <TableCell key={cell.id}>
          {accession !== "" ? (
            <TextInput
              id={cell.id + cell.info.header}
              labelText=""
              type="number"
              min="0"
              value={cell.value || ""}
              onChange={(e) =>
                updateExistingTestField(row.id, "quantity", e.target.value)
              }
            ></TextInput>
          ) : (
            ""
          )}
        </TableCell>
      );
    } else if (cell.info.header === "unitOfMeasureId") {
      const sampleTypeId = row.cells.find(
        (entry) => entry.info.header === "sampleTypeId",
      )?.value;
      const availableUoms = getAvailableUomsForSampleType(sampleTypeId);
      const availableUomsWithCurrent =
        cell.value &&
        !availableUoms.some((uom) => String(uom.id) === String(cell.value))
          ? [
              ...availableUoms,
              ...uomList.filter((uom) => String(uom.id) === String(cell.value)),
            ]
          : availableUoms;
      return (
        <TableCell key={cell.id}>
          {accession !== "" ? (
            <Select
              id={cell.id + cell.info.header}
              labelText=""
              value={cell.value || ""}
              onChange={(e) =>
                updateExistingTestField(
                  row.id,
                  "unitOfMeasureId",
                  e.target.value,
                )
              }
            >
              <SelectItem value="" text="Select units" />
              {availableUomsWithCurrent.map((uom) => (
                <SelectItem key={uom.id} value={uom.id} text={uom.value} />
              ))}
            </Select>
          ) : (
            ""
          )}
        </TableCell>
      );
    } else if (cell.info.header === "collector") {
      return (
        <TableCell key={cell.id}>
          {accession !== "" ? (
            <TextInput
              id={cell.id + cell.info.header}
              labelText=""
              value={cell.value || ""}
              onChange={(e) =>
                updateExistingTestField(row.id, "collector", e.target.value)
              }
            ></TextInput>
          ) : (
            ""
          )}
        </TableCell>
      );
    } else if (cell.info.header === "removeSample") {
      return (
        <>
          {accession !== "" ? (
            <TableCell key={cell.id}>
              <Checkbox
                id={cell.id + cell.info.header}
                labelText=""
                name="removeSample"
                checked={cell.value}
                onChange={(e) => handleChecked(e, row.id)}
              ></Checkbox>
            </TableCell>
          ) : (
            <TableCell key={cell.id}></TableCell>
          )}
        </>
      );
    } else if (cell.info.header === "testName") {
      return <TableCell key={cell.id}>{cell.value}</TableCell>;
    } else if (cell.info.header === "hasResults") {
      return (
        <TableCell key={cell.id}>
          <Checkbox
            id={cell.id + cell.info.header}
            labelText=""
            checked={cell.value}
          ></Checkbox>
        </TableCell>
      );
    } else if (cell.info.header === "canceled") {
      return (
        <TableCell key={cell.id}>
          <Checkbox
            id={cell.id + cell.info.header}
            labelText=""
            name="canceled"
            checked={cell.value}
            onChange={(e) => handleChecked(e, row.id)}
          ></Checkbox>
        </TableCell>
      );
    } else if (cell.info.header === "add") {
      return (
        <TableCell key={cell.id}>
          <Checkbox
            id={cell.id + cell.info.header}
            labelText=""
            name="add"
            checked={cell.value}
            onChange={(e) => handleChecked(e, row.id)}
          ></Checkbox>
        </TableCell>
      );
    } else {
      return <TableCell key={cell.id}></TableCell>;
    }
  };
  const existingSamplesWithAdditionalFields =
    getExistingSamplesForAdditionalFields();
  return (
    <>
      {!hideExistingSamplesSections && (
        <div className="orderLegendBody">
          <Column lg={16}>
            <DataTable
              rows={formatTestsObject(orderFormValues.existingTests)}
              headers={OrderCurrentTestsHeaders}
              isSortable
            >
              {({ rows, headers, getHeaderProps, getTableProps }) => (
                <TableContainer
                  title={intl.formatMessage({
                    id: "currentests.title",
                  })}
                >
                  <Table {...getTableProps()}>
                    <TableHead>
                      <TableRow>
                        {headers.map((header) => (
                          <TableHeader
                            key={header.key}
                            {...getHeaderProps({
                              header,
                            })}
                          >
                            {header.header}
                          </TableHeader>
                        ))}
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      <>
                        {rows
                          .slice((page - 1) * pageSize)
                          .slice(0, pageSize)
                          .map((row) => (
                            <TableRow key={row.id}>
                              {row.cells.map((cell) => renderCell(cell, row))}
                            </TableRow>
                          ))}
                      </>
                    </TableBody>
                  </Table>
                </TableContainer>
              )}
            </DataTable>
            <Pagination
              onChange={handlePageChange}
              page={page}
              pageSize={pageSize}
              pageSizes={[5, 10, 20, 30]}
              totalItems={orderFormValues.existingTests.length}
              forwardText={intl.formatMessage({
                id: "pagination.forward",
              })}
              backwardText={intl.formatMessage({
                id: "pagination.backward",
              })}
              itemRangeText={(min, max, total) =>
                intl.formatMessage(
                  {
                    id: "pagination.item-range",
                  },
                  {
                    min: min,
                    max: max,
                    total: total,
                  },
                )
              }
              itemsPerPageText={intl.formatMessage({
                id: "pagination.items-per-page",
              })}
              itemText={(min, max) =>
                intl.formatMessage(
                  {
                    id: "pagination.item",
                  },
                  {
                    min: min,
                    max: max,
                  },
                )
              }
              pageNumberText={intl.formatMessage({
                id: "pagination.page-number",
              })}
              pageRangeText={(_current, total) =>
                intl.formatMessage(
                  {
                    id: "pagination.page-range",
                  },
                  {
                    total: total,
                  },
                )
              }
              pageText={(page, pagesUnknown) =>
                intl.formatMessage(
                  {
                    id: "pagination.page",
                  },
                  {
                    page: pagesUnknown ? "" : page,
                  },
                )
              }
            />
          </Column>
        </div>
      )}
      {!hideExistingSamplesSections &&
        existingSamplesWithAdditionalFields.length > 0 && (
          <div className="orderLegendBody">
            <Column lg={16}>
              <h3>
                <FormattedMessage id="sample.additional.fields.heading" />
              </h3>
              {existingSamplesWithAdditionalFields.map((sample) => (
                <div
                  className="sampleType"
                  key={`existing_sample_additional_fields_${sample.sampleItemId}`}
                >
                  <h4>
                    {sample.accessionNumber || sample.sampleItemId}{" "}
                    {sample.sampleType ? `- ${sample.sampleType}` : ""}
                  </h4>
                  <div className="inlineDiv">
                    {sample.additionalFields.map((field, fieldIndex) => (
                      <div
                        key={`existing_sample_additional_field_${sample.sampleItemId}_${field.fieldKey}_${fieldIndex}`}
                        className="inputText"
                        style={{
                          width: "100%",
                        }}
                      >
                        {renderExistingSampleAdditionalField(sample, field)}
                      </div>
                    ))}
                  </div>
                </div>
              ))}
            </Column>
          </div>
        )}
      {false && (
        <div className="orderLegendBody">
          <Column lg={16}>
            <DataTable
              rows={formatTestsObject(orderFormValues.possibleTests)}
              headers={OrderPossibleTestsHeaders}
              isSortable
            >
              {({ rows, headers, getHeaderProps, getTableProps }) => (
                <TableContainer
                  title={intl.formatMessage({
                    id: "availabletests.title",
                  })}
                >
                  <Table {...getTableProps()}>
                    <TableHead>
                      <TableRow>
                        {headers.map((header) => (
                          <TableHeader
                            key={header.key}
                            {...getHeaderProps({
                              header,
                            })}
                          >
                            {header.header}
                          </TableHeader>
                        ))}
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      <>
                        {rows
                          .slice((page2 - 1) * pageSize2)
                          .slice(0, pageSize2)
                          .map((row) => (
                            <TableRow key={row.id}>
                              {row.cells.map((cell) => renderCell(cell, row))}
                            </TableRow>
                          ))}
                      </>
                    </TableBody>
                  </Table>
                </TableContainer>
              )}
            </DataTable>
            <Pagination
              onChange={handlePageChange2}
              page={page2}
              pageSize={pageSize2}
              pageSizes={[5, 10, 20, 30]}
              totalItems={orderFormValues.possibleTests.length}
              forwardText={intl.formatMessage({
                id: "pagination.forward",
              })}
              backwardText={intl.formatMessage({
                id: "pagination.backward",
              })}
              itemRangeText={(min, max, total) =>
                intl.formatMessage(
                  {
                    id: "pagination.item-range",
                  },
                  {
                    min: min,
                    max: max,
                    total: total,
                  },
                )
              }
              itemsPerPageText={intl.formatMessage({
                id: "pagination.items-per-page",
              })}
              itemText={(min, max) =>
                intl.formatMessage(
                  {
                    id: "pagination.item",
                  },
                  {
                    min: min,
                    max: max,
                  },
                )
              }
              pageNumberText={intl.formatMessage({
                id: "pagination.page-number",
              })}
              pageRangeText={(_current, total) =>
                intl.formatMessage(
                  {
                    id: "pagination.page-range",
                  },
                  {
                    total: total,
                  },
                )
              }
              pageText={(page, pagesUnknown) =>
                intl.formatMessage(
                  {
                    id: "pagination.page",
                  },
                  {
                    page: pagesUnknown ? "" : page,
                  },
                )
              }
            />
          </Column>
        </div>
      )}
      <Stack gap={10}>
        <div className="orderLegendBody">
          <h3>
            <FormattedMessage id="order.sample.section.heading" />
          </h3>
          {samples.map((sample, i) => {
            return (
              <div
                className="sampleType"
                key={
                  sample.existingSampleItemId
                    ? `existing-${sample.existingSampleItemId}`
                    : `new-${sample.index ?? i}`
                }
              >
                <h4>
                  <FormattedMessage id="order.sample.card.label" /> {i + 1}
                </h4>
                <Link href="#" onClick={(e) => handleRemoveSample(e, sample)}>
                  {<FormattedMessage id="sample.remove.action" />}
                </Link>
                <SampleType
                  index={i}
                  rejectSampleReasons={rejectSampleReasons}
                  removeSample={removeSample}
                  sample={sample}
                  lockedTestIds={sample.lockedTestIds}
                  setSample={(newSample) => {
                    let newSamples = [...samples];
                    newSamples[i] = newSample;
                    setSamples(newSamples);
                  }}
                  sampleTypeObject={sampleTypeObject}
                  error={error}
                  patientId={props.patientId || ""}
                  disableSampleTypeSelection={Boolean(
                    sample.existingSampleItemId,
                  )}
                />
              </div>
            );
          })}
          <Row>
            <div className="inlineDiv">
              <Button onClick={handleAddNewSample}>
                {<FormattedMessage id="order.sample.add.action" />}
                &nbsp; &nbsp;
                <Add size={16} />
              </Button>
            </div>
          </Row>
        </div>
      </Stack>
    </>
  );
};
export default EditSample;
