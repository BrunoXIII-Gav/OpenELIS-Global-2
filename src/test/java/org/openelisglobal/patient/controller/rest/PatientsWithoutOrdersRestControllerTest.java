package org.openelisglobal.patient.controller.rest;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.common.action.IActionConstants;
import org.openelisglobal.common.rest.provider.PatientDashBoardProvider;
import org.openelisglobal.login.valueholder.UserSessionData;
import org.openelisglobal.patient.form.PatientWithoutOrderRow;
import org.openelisglobal.patient.form.PatientsWithoutOrdersPage;
import org.openelisglobal.patient.service.PatientsWithoutOrdersService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

public class PatientsWithoutOrdersRestControllerTest {
    private PatientsWithoutOrdersService service;
    private MockMvc mvc;
    private UserSessionData session;

    @Before
    public void setup() {
        service = mock(PatientsWithoutOrdersService.class);
        mvc = MockMvcBuilders
                .standaloneSetup(new PatientsWithoutOrdersRestController(service), new PatientDashBoardProvider())
                .build();
        session = mock(UserSessionData.class);
        when(session.getSystemUserId()).thenReturn(7);
    }

    @Test
    public void specificRouteReturnsPatientRowsAndDoesNotUseTheOrderTileEnumRoute() throws Exception {
        when(service.getPatients("7", 2, 10)).thenReturn(new PatientsWithoutOrdersPage(
                List.of(new PatientWithoutOrderRow("10", "5425", "editor")), 11));
        mvc.perform(get("/rest/home-dashboard/PATIENTS_WITHOUT_ORDERS").param("page", "2")
                .param("pageSize", "10").sessionAttr(IActionConstants.USER_SESSION_DATA, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(11))
                .andExpect(jsonPath("$.displayItems[0].patientId").value("5425"))
                .andExpect(jsonPath("$.displayItems[0].lastModifiedBy").value("editor"));
    }

    @Test
    public void unauthorizedSummaryDoesNotExposeCounts() throws Exception {
        mvc.perform(get("/rest/home-dashboard/PATIENTS_WITHOUT_ORDERS/summary")
                .sessionAttr(IActionConstants.USER_SESSION_DATA, session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(false)).andExpect(jsonPath("$.total").value(0));
        verify(service, never()).countPatients(anyString());
    }

    @Test
    public void invalidPageReturnsBadRequest() throws Exception {
        when(service.getPatients("7", 0, 100)).thenThrow(new IllegalArgumentException("Invalid dashboard pagination"));
        mvc.perform(get("/rest/home-dashboard/PATIENTS_WITHOUT_ORDERS").param("page", "0")
                .sessionAttr(IActionConstants.USER_SESSION_DATA, session)).andExpect(status().isBadRequest());
    }
}
