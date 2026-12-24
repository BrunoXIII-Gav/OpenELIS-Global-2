import { Breadcrumb, BreadcrumbItem, Column, Grid } from "@carbon/react";
import React from "react";
import useInAppNavigation from "./useInAppNavigation";
import { useIntl } from "react-intl";

const PageBreadCrumb = ({ breadcrumbs }) => {
  const intl = useIntl();
  const navigate = useInAppNavigation();

  return (
    <Grid fullWidth={true}>
      <Column lg={16} md={8} sm={4}>
        <Breadcrumb>
          {breadcrumbs.map((breadcrumb, index) => {
            return (
              <BreadcrumbItem
                key={index}
                href={breadcrumb.link}
                onClick={navigate(breadcrumb.link)}
              >
                {intl.formatMessage({ id: `${breadcrumb.label}` })}
              </BreadcrumbItem>
            );
          })}
        </Breadcrumb>
      </Column>
    </Grid>
  );
};

export default PageBreadCrumb;
