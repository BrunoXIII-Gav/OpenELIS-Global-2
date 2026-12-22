import React, { useEffect, useState } from "react";
import {
  Button,
  Grid,
  Column,
  Heading,
  Section,
  Search,
  Select,
  SelectItem,
  Checkbox,
  Loading,
  InlineNotification,
  DataTable,
  Table,
  TableHead,
  TableRow,
  TableHeader,
  TableBody,
  TableCell,
  TableSelectRow,
  TableContainer,
  Pagination,
  Tile,
} from "@carbon/react";
import { useIntl } from "react-intl";
import { getFromOpenElisServer } from "../../utils/Utils";
import PageBreadCrumb from "../../common/PageBreadCrumb";
import RecordLifecycleActions from "../../recordLifecycle/RecordLifecycleActions";
import { lifecycleGet } from "../../recordLifecycle/lifecycleApi";
import "./user-management.scss";

const breadcrumbs = [
  { label: "home.label", link: "/" },
  { label: "breadcrums.admin.managment", link: "/MasterListsPage" },
  {
    label: "unifiedSystemUser.browser.title",
    link: "/MasterListsPage/userManagement",
  },
];
export default function UserManagement() {
  const intl = useIntl();
  const t = (id) => intl.formatMessage({ id });
  const [status, setStatus] = useState("active");
  const [search, setSearch] = useState("");
  const [role, setRole] = useState("");
  const [adminsOnly, setAdminsOnly] = useState(false);
  const [rows, setRows] = useState([]);
  const [sections, setSections] = useState([]);
  const [selected, setSelected] = useState(null);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [access, setAccess] = useState({});
  useEffect(() => {
    lifecycleGet("/access")
      .then(setAccess)
      .catch(() => setAccess({}));
  }, []);
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setFailed(false);
    setSelected(null);
    setPage(1);
    const query = new URLSearchParams({
      search: "Y",
      searchString: search,
      startingRecNo: "1",
      status,
      roleFilter: role,
      filter: adminsOnly ? "isAdmin" : "",
    });
    getFromOpenElisServer(
      `/rest/SearchUnifiedSystemUserMenu?${query}`,
      (response) => {
        if (controller.signal.aborted) return;
        if (!Array.isArray(response?.menuList)) {
          setFailed(true);
          setRows([]);
        } else {
          setRows(
            response.menuList.map((user) => ({
              ...user,
              id: user.systemUserId,
            })),
          );
          setSections(response.testSections || []);
        }
        setLoading(false);
      },
      controller.signal,
    );
    return () => controller.abort();
  }, [search, status, role, adminsOnly, revision]);
  const headers = [
    ["firstName", "systemuser.firstName"],
    ["lastName", "systemuser.lastName"],
    ["loginName", "systemuser.loginName"],
    ["expDate", "login.password.expired.date"],
    ["locked", "login.account.locked"],
    ["disabled", "login.account.disabled"],
    ["active", "systemuser.isActive"],
    ["timeout", "login.timeout"],
  ].map(([key, label]) => ({ key, header: t(label) }));
  return (
    <div className="adminPageContent">
      <PageBreadCrumb breadcrumbs={breadcrumbs} />
      <Grid fullWidth className="user-management">
        <Column lg={16} md={8} sm={4}>
          <Section>
            <Heading>{t("unifiedSystemUser.browser.title")}</Heading>
          </Section>
          <p className="user-management-instruction">
            {t("user.select.instruction")}
          </p>
          <div className="user-management-actions">
            {access.manageUsers && (
              <>
                <Button
                  kind="secondary"
                  size="lg"
                  className="user-management-action-button"
                  disabled={!selected}
                  onClick={() =>
                    window.location.assign(
                      `/MasterListsPage/userEdit?ID=${encodeURIComponent(selected.combinedUserID)}`,
                    )
                  }
                >
                  {t("record.lifecycle.modifyUser")}
                </Button>
                <Button
                  size="lg"
                  className="user-management-action-button"
                  onClick={() =>
                    window.location.assign(
                      "/MasterListsPage/userEdit?ID=0&startingRecNo=1&roleFilter=",
                    )
                  }
                >
                  {t("record.lifecycle.addUser")}
                </Button>
              </>
            )}
            {selected && (
              <RecordLifecycleActions
                targetType="user"
                targetId={selected.id}
                buttonSize="lg"
                buttonClassName="user-management-action-button"
                onChanged={() => {
                  setSelected(null);
                  setRevision((value) => value + 1);
                }}
              />
            )}
          </div>
        </Column>
        <Column lg={16} md={8} sm={4}>
          <Tile className="user-management-content">
            <Grid fullWidth>
              <Column lg={16} md={8} sm={4} className="user-management-search">
                <Search
                  id="user-name-search-bar"
                  labelText={t("unifiedSystemUser.browser.search")}
                  placeholder={t(
                    "unifiedSystemUser.browser.search.placeholder",
                  )}
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                />
              </Column>
              <Column lg={4} md={3} sm={4} className="user-management-filter">
                <Select
                  id="user-state"
                  labelText={t("record.lifecycle.status")}
                  value={status}
                  onChange={(event) => setStatus(event.target.value)}
                >
                  {["active", "inactive", "all"].map((state) => (
                    <SelectItem
                      key={state}
                      value={state}
                      text={t(`record.lifecycle.filter.${state}`)}
                    />
                  ))}
                </Select>
              </Column>
              <Column lg={6} md={3} sm={4} className="user-management-filter">
                <Select
                  id="user-role-filter"
                  labelText={t("menu.label.filter.role")}
                  value={role}
                  onChange={(event) => setRole(event.target.value)}
                >
                  <SelectItem
                    value=""
                    text={t("record.lifecycle.filter.all")}
                  />
                  {sections.map((section) => (
                    <SelectItem
                      key={section.id}
                      value={section.id}
                      text={section.value}
                    />
                  ))}
                </Select>
              </Column>
              <Column
                lg={6}
                md={2}
                sm={4}
                className="user-management-filter user-management-admin-filter"
              >
                <Checkbox
                  id="only-administrator"
                  labelText={t("menu.label.filter.admin")}
                  checked={adminsOnly}
                  onChange={(_, { checked }) => setAdminsOnly(checked)}
                />
              </Column>
              <Column lg={16} md={8} sm={4}>
                {loading && <Loading withOverlay={false} />}
                {failed && (
                  <InlineNotification
                    kind="error"
                    title={t("record.lifecycle.unavailable")}
                    hideCloseButton
                  />
                )}
                <DataTable
                  rows={rows.slice((page - 1) * pageSize, page * pageSize)}
                  headers={headers}
                >
                  {({
                    rows: visibleRows,
                    headers: visibleHeaders,
                    getTableProps,
                    getHeaderProps,
                  }) => (
                    <TableContainer>
                      <Table {...getTableProps()}>
                        <TableHead>
                          <TableRow>
                            <TableHeader>
                              {t("unifiedSystemUser.select")}
                            </TableHeader>
                            {visibleHeaders.map((header) => (
                              <TableHeader
                                key={header.key}
                                {...getHeaderProps({ header })}
                              >
                                {header.header}
                              </TableHeader>
                            ))}
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {visibleRows.map((row) => (
                            <TableRow
                              key={row.id}
                              onClick={(event) => {
                                // Carbon's radio label also bubbles a click before the input.
                                // Only ordinary row cells should toggle the row selection.
                                if (event.target.closest("input, label"))
                                  return;
                                setSelected(
                                  selected?.id === row.id
                                    ? null
                                    : rows.find((user) => user.id === row.id),
                                );
                              }}
                            >
                              <TableSelectRow
                                id={`select-user-${row.id}`}
                                radio
                                checked={selected?.id === row.id}
                                name="selected-user"
                                ariaLabel={t("unifiedSystemUser.select")}
                                onSelect={(event) => {
                                  event.stopPropagation();
                                  setSelected(
                                    rows.find((user) => user.id === row.id),
                                  );
                                }}
                              />
                              {row.cells.map((cell) => (
                                <TableCell key={cell.id}>
                                  {cell.value}
                                </TableCell>
                              ))}
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </TableContainer>
                  )}
                </DataTable>
                <Pagination
                  page={page}
                  pageSize={pageSize}
                  pageSizes={[10, 20, 50]}
                  totalItems={rows.length}
                  onChange={({ page: nextPage, pageSize: size }) => {
                    setPage(nextPage);
                    setPageSize(size);
                    setSelected(null);
                  }}
                  backwardText={t("pagination.backward")}
                  forwardText={t("pagination.forward")}
                  itemsPerPageText={t("pagination.items-per-page")}
                  pageNumberText={t("pagination.page-number")}
                  itemRangeText={(min, max, total) =>
                    intl.formatMessage(
                      { id: "pagination.item-range" },
                      { min, max, total },
                    )
                  }
                />
              </Column>
            </Grid>
          </Tile>
        </Column>
      </Grid>
    </div>
  );
}
