import {
  useContext,
  useState,
  useCallback,
  useEffect,
  useRef,
  useMemo,
} from "react";
import {
  Heading,
  Loading,
  Grid,
  Column,
  Section,
  ClickableTile,
  Toggle,
} from "@carbon/react";
import {
  getFromOpenElisServer,
  postToOpenElisServerJsonResponse,
} from "../../utils/Utils.js";
import { NotificationContext } from "../../layout/Layout.js";
import {
  AlertDialog,
  NotificationKinds,
} from "../../common/CustomNotification.js";
import { FormattedMessage, injectIntl, useIntl } from "react-intl";
import PageBreadCrumb from "../../common/PageBreadCrumb.js";
import { CustomShowGuide } from "./customComponents/CustomShowGuide.js";
import { TestStepForm } from "./customComponents/TestStepForm.js";
import { mapTestCatBeanToFormData } from "./customComponents/TestFormData.js";
import SearchTestNames from "./SearchTestNames";
import TestModifyFilters from "./TestModifyFilters";

let breadcrumbs = [
  { label: "home.label", link: "/" },
  { label: "breadcrums.admin.managment", link: "/MasterListsPage" },
  {
    label: "master.lists.page.test.management",
    link: "/MasterListsPage/testManagementConfigMenu",
  },
  {
    label: "configuration.test.modify",
    link: "/MasterListsPage/TestModifyEntry",
  },
];

function TestModifyEntry() {
  const { notificationVisible, setNotificationVisible, addNotification } =
    useContext(NotificationContext);

  const intl = useIntl();
  const [isLoading, setIsLoading] = useState(false);
  const [testMonifyList, setTestModifyList] = useState({});
  const [filteredTests, setFilteredTests] = useState([]);
  const [searchFilteredTests, setSearchFilteredTests] = useState([]);
  const [showGuide, setShowGuide] = useState(false);
  const [selectedTestIdToEdit, setSelectedTestIdToEdit] = useState(null);
  const [selectedSampleType, setSelectedSampleType] = useState("");
  const [selectedTestSection, setSelectedTestSection] = useState("");

  const componentMounted = useRef(false);
  const listRequest = useRef(null);
  const editInitialData = useMemo(
    () =>
      selectedTestIdToEdit
        ? mapTestCatBeanToFormData(
            testMonifyList?.testCatBeanList?.find(
              (test) => test.id === selectedTestIdToEdit,
            ),
          )
        : null,
    [selectedTestIdToEdit, testMonifyList],
  );

  const handleToggleShowGuide = () => {
    setShowGuide(!showGuide);
  };

  // Internal helper that actually calls the backend
  const handleApiCall = useCallback((queryParams) => {
    setIsLoading(true);
    const apiUrl = queryParams
      ? `/rest/TestModifyEntry?${queryParams}`
      : "/rest/TestModifyEntry";

    listRequest.current?.abort();
    const controller = new AbortController();
    listRequest.current = controller;
    getFromOpenElisServer(
      apiUrl,
      (res) => {
        if (controller.signal.aborted) return;
        if (res?.testCatBeanList) {
          // Convert to expected format for UI
          const testListFormat = res.testCatBeanList.map((test) => ({
            id: test.id,
            value:
              test.localization?.english ||
              test.localization?.french ||
              "Unknown Test",
          }));

          setFilteredTests(testListFormat);
          setSearchFilteredTests(testListFormat);
          setTestModifyList(res);
        } else {
          // If no filters or no results, handle empty state
          const emptyList = [];
          setFilteredTests(emptyList);
          setSearchFilteredTests(emptyList);
          if (queryParams) {
            // Only update test list if we have query params (filtered request)
            setTestModifyList({ ...res, testCatBeanList: [] });
          }
        }
        setIsLoading(false);
      },
      controller.signal,
    );
  }, []);

  // Handle clearing filters from TestModifyFilters component
  const handleClearFilters = useCallback(() => {
    listRequest.current?.abort();
    setIsLoading(false);
    // Clear the test results immediately
    setFilteredTests([]);
    setSearchFilteredTests([]);
    setSelectedSampleType("");
    setSelectedTestSection("");
  }, []);

  // Called when user changes either filter dropdown
  const handleFilterChange = useCallback(
    (sampleType, testSection) => {
      setSelectedSampleType(sampleType);
      setSelectedTestSection(testSection);

      const hasFilters =
        sampleType?.trim() !== "" || testSection?.trim() !== "";

      if (hasFilters) {
        const params = new URLSearchParams();
        if (sampleType && sampleType.trim() !== "") {
          params.append("sampleType", sampleType);
        }
        if (testSection && testSection.trim() !== "") {
          params.append("testSection", testSection);
        }
        handleApiCall(params.toString());
      } else {
        handleClearFilters();
      }
    },
    [handleApiCall, handleClearFilters],
  );

  // Handle search within filtered tests
  const handleTestsFilter = useCallback((searchFiltered) => {
    setSearchFilteredTests(searchFiltered);
  }, []);

  const handleCancelEdit = useCallback(() => {
    setSelectedTestIdToEdit(null);
  }, []);

  // Load filter metadata on component mount (sample types, test sections, etc.)
  useEffect(() => {
    componentMounted.current = true;
    setIsLoading(true);

    // Load only filter metadata, not test data
    getFromOpenElisServer(`/rest/TestModifyEntry`, (res) => {
      if (res) {
        setTestModifyList(res);
      }
      setIsLoading(false);
    });
    return () => {
      componentMounted.current = false;
      listRequest.current?.abort();
    };
  }, []);

  const handleTestModifyEntryPostCall = (values) => {
    if (!values) {
      addNotification({
        kind: NotificationKinds.error,
        title: intl.formatMessage({ id: "notification.title" }),
        message: "Form submission failed due to missing data.",
      });
      setNotificationVisible(true);
      return;
    }
    setIsLoading(true);
    postToOpenElisServerJsonResponse(
      `/rest/TestModifyEntry`,
      JSON.stringify({ jsonWad: JSON.stringify(values) }),
      (res) => {
        handleTestModifyEntryPostCallBack(res);
      },
    );
  };

  const handleTestModifyEntryPostCallBack = (res) => {
    setIsLoading(false);
    const isErrorResponse =
      !res || res.status >= 400 || res.statusCode >= 400 || res.error;

    if (!isErrorResponse) {
      addNotification({
        title: intl.formatMessage({
          id: "notification.title",
        }),
        message: intl.formatMessage({
          id: "notification.user.post.save.success",
        }),
        kind: NotificationKinds.success,
      });
      setNotificationVisible(true);
      setSelectedTestIdToEdit(null);
      const params = new URLSearchParams();
      if (selectedSampleType) params.set("sampleType", selectedSampleType);
      if (selectedTestSection) params.set("testSection", selectedTestSection);
      handleApiCall(params.toString());
    } else {
      const backendMessage =
        res?.message ||
        res?.error ||
        intl.formatMessage({ id: "server.error.msg" });
      addNotification({
        kind: NotificationKinds.error,
        title: intl.formatMessage({ id: "notification.title" }),
        message: backendMessage,
      });
      setNotificationVisible(true);
    }
  };

  const rows = [
    {
      id: "name",
      field: intl.formatMessage({ id: "field.name" }),
      description: <FormattedMessage id="test.description.name" />,
    },
    {
      id: "reportName",
      field: intl.formatMessage({ id: "field.reportName" }),
      description: <FormattedMessage id="test.description.reportName" />,
    },
    {
      id: "testSection",
      field: intl.formatMessage({ id: "field.testSection" }),
      description: <FormattedMessage id="test.description.testSection" />,
    },
    {
      id: "panel",
      field: intl.formatMessage({ id: "field.panel" }),
      description: <FormattedMessage id="test.description.panel" />,
    },
    {
      id: "uom",
      field: intl.formatMessage({ id: "field.uom" }),
      description: <FormattedMessage id="test.description.uom" />,
    },
    {
      id: "resultType",
      field: intl.formatMessage({ id: "field.resultType" }),
      description: (
        <>
          <p>
            <FormattedMessage id="description.resultType.kind" />
          </p>
          <ul>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.numeric" />
              </strong>
              <FormattedMessage id="description.resultType.numericDesc" />
            </li>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.alphanumeric" />
              </strong>
              <FormattedMessage id="description.resultType.alphanumericDesc" />
            </li>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.textArea" />
              </strong>
              <FormattedMessage id="description.resultType.textAreaDesc" />
            </li>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.selectList" />
              </strong>
              <FormattedMessage id="description.resultType.selectListDesc" />
            </li>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.multiSelectList" />
              </strong>
              <FormattedMessage id="description.resultType.multiSelectListDesc" />
            </li>
            <li>
              <strong>
                <FormattedMessage id="description.resultType.cascadingMultiSelectList" />
              </strong>
              <FormattedMessage id="description.resultType.cascadingMultiSelectListDesc" />
            </li>
          </ul>
        </>
      ),
    },
    {
      id: "active",
      field: intl.formatMessage({ id: "test.field.active" }),
      description: <FormattedMessage id="test.description.active" />,
    },
    {
      id: "orderable",
      field: intl.formatMessage({ id: "test.field.orderable" }),
      description: <FormattedMessage id="test.description.orderable" />,
    },
    {
      id: "directSampleUsageEnabled",
      field: intl.formatMessage({ id: "test.field.directSampleUsage" }),
      description: <FormattedMessage id="test.description.directSampleUsage" />,
    },
    {
      id: "allowProcessingInAlternateFlow",
      field: intl.formatMessage({ id: "test.allowProcessingInAlternateFlow" }),
      description: (
        <FormattedMessage id="test.description.allowProcessingInAlternateFlow" />
      ),
    },
    {
      id: "skipValidationWhenParentComplete",
      field: intl.formatMessage({
        id: "test.field.skipValidationWhenParentComplete",
      }),
      description: (
        <FormattedMessage id="test.description.skipValidationWhenParentComplete" />
      ),
    },
  ];

  return (
    <>
      {isLoading && <Loading />}
      {notificationVisible === true ? <AlertDialog /> : ""}
      <div className="adminPageContent">
        <PageBreadCrumb breadcrumbs={breadcrumbs} />
        <div className="orderLegendBody">
          <Grid fullWidth={true}>
            <Column lg={16} md={8} sm={4}>
              <Section>
                <Heading>
                  <FormattedMessage id="configuration.test.modify" />
                </Heading>
              </Section>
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
                      <FormattedMessage id="label.viewtestCatalog" />
                    </Heading>
                  </Section>
                </Section>
              </Section>
            </Column>
            <Column lg={16} md={8} sm={4}>
              <Toggle
                id="toggle"
                labelText={<FormattedMessage id="test.show.guide" />}
                labelA={intl.formatMessage({ id: "gps.manual.entry.off" })}
                labelB={intl.formatMessage({ id: "gps.manual.entry.on" })}
                onClick={handleToggleShowGuide}
              />
            </Column>
          </Grid>
          {showGuide && <CustomShowGuide rows={rows} />}
          <br />
          <hr />
          <br />
          {!selectedTestIdToEdit && (
            <>
              <TestModifyFilters
                sampleTypeList={testMonifyList?.sampleTypeList}
                labUnitList={testMonifyList?.labUnitList}
                selectedSampleType={selectedSampleType}
                selectedTestSection={selectedTestSection}
                onFilterChange={handleFilterChange}
                onClearFilters={handleClearFilters}
              />
              <br />
              <hr />
              <br />
              {filteredTests.length > 0 && (
                <>
                  <Grid fullWidth={true}>
                    <Column lg={8} md={4} sm={2}>
                      <Section>
                        <Section>
                          <Section>
                            <Heading>
                              <FormattedMessage id="test.modify.header.modify" />
                            </Heading>
                          </Section>
                        </Section>
                      </Section>
                    </Column>
                    <Column lg={8} md={4} sm={2}>
                      <Section>
                        <Heading>
                          <SearchTestNames
                            testNames={filteredTests}
                            onFilter={handleTestsFilter}
                          />
                        </Heading>
                      </Section>
                    </Column>
                  </Grid>
                  <br />
                  <hr />
                </>
              )}
            </>
          )}
          {!selectedTestIdToEdit && (
            <>
              <br />
              <hr />
            </>
          )}
          {selectedTestIdToEdit ? (
            <>
              <TestStepForm
                initialData={editInitialData}
                postCall={handleTestModifyEntryPostCall}
                cancelCall={handleCancelEdit}
                mode="edit"
              />
            </>
          ) : (
            <>
              {searchFilteredTests && searchFilteredTests.length > 0 ? (
                <>
                  <Grid fullWidth={true}>
                    {searchFilteredTests.map((test) => (
                      <Column
                        style={{ margin: "2px" }}
                        lg={4}
                        md={4}
                        sm={2}
                        key={test.id}
                      >
                        <ClickableTile
                          id={test.id}
                          onClick={() => {
                            setSelectedTestIdToEdit(test.id);
                          }}
                        >
                          {test.value}
                        </ClickableTile>
                      </Column>
                    ))}
                  </Grid>
                </>
              ) : filteredTests.length === 0 ? (
                <>
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Section>
                        <p>
                          <FormattedMessage id="configuration.test.modify.filter.selectToBegin" />
                        </p>
                      </Section>
                    </Column>
                  </Grid>
                </>
              ) : (
                <>
                  <Grid fullWidth={true}>
                    <Column lg={16} md={8} sm={4}>
                      <Section>
                        <p>
                          <FormattedMessage id="configuration.test.modify.filter.noTestsFound" />
                        </p>
                      </Section>
                    </Column>
                  </Grid>
                </>
              )}
            </>
          )}
          <hr />
          <br />
        </div>
      </div>
    </>
  );
}

export default injectIntl(TestModifyEntry);
