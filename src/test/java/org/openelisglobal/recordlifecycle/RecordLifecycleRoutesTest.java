package org.openelisglobal.recordlifecycle;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.Test;
import org.openelisglobal.recordlifecycle.controller.RecordLifecycleRestController;
import org.openelisglobal.recordlifecycle.service.RecordLifecycleService;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

public class RecordLifecycleRoutesTest {
    @Test
    public void removedRequestApprovalAndApprovedExecutionRoutesCannotBeUsed() throws Exception {
        var service = mock(RecordLifecycleService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new RecordLifecycleRestController(service)).build();
        for (String path : new String[] { "/patient/30/request", "/requests/old/approve", "/requests/old/execute" })
            mvc.perform(post("/rest/record-lifecycle" + path)).andExpect(status().isNotFound());
        verifyZeroInteractions(service);
    }
}
