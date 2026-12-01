package com.assessment.txn;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
//import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

@SpringBootTest(properties = {"txn.admin-token=test-token-0123456789"})
//@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiServerTest {

    @Autowired MockMvc mvc;

    private static final String BODY =
            "{\"transactionId\":\"TXN-1\",\"sequenceNumber\":1,\"accountId\":\"ACC-201\",\"transactionType\":\"CREDIT\",\"amount\":100,\"currency\":\"USD\"}";

    @Test
    void acceptedThenDuplicate() throws Exception {
        mvc.perform(post("/transactions").contentType(MediaType.APPLICATION_JSON).header("Idempotency-Key", "REQ-1").content(BODY))
                .andExpect(status().isAccepted()).andExpect(header().string("Location", "/transactions/1"))
                .andExpect(jsonPath("$.account").value("****201"));
        mvc.perform(post("/transactions").contentType(MediaType.APPLICATION_JSON).header("Idempotency-Key", "REQ-1").content(BODY))
                .andExpect(status().isOk());
        mvc.perform(get("/transactions/1")).andExpect(status().isOk());
        mvc.perform(get("/transactions/999")).andExpect(status().isNotFound());
        mvc.perform(get("/report")).andExpect(status().isOk());
    }

    @Test
    void validationAndProtocolErrors() throws Exception {
        mvc.perform(post("/transactions").contentType(MediaType.APPLICATION_JSON).header("Idempotency-Key", "REQ-2")
                        .content("{\"transactionId\":\"TXN-2\",\"sequenceNumber\":1,\"accountId\":\"A1\",\"transactionType\":\"CREDIT\",\"amount\":0,\"currency\":\"USD\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/transactions").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isBadRequest());
        mvc.perform(post("/transactions").contentType(MediaType.APPLICATION_JSON).header("Idempotency-Key", "R").content("{not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/transactions").contentType(MediaType.TEXT_PLAIN).header("Idempotency-Key", "R").content(BODY))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(put("/transactions")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void adminRequiresToken() throws Exception {
        mvc.perform(post("/admin/replay-failed")).andExpect(status().isUnauthorized());
        mvc.perform(post("/admin/replay-failed").header("Authorization", "Bearer wrong-wrong-wrong-1")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/replay-failed").header("Authorization", "Bearer test-token-0123456789"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(0));
        mvc.perform(post("/admin/faults").header("Authorization", "Bearer test-token-0123456789")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"spec\":\"TXN-1:FAIL_AFTER_APPLY*2\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/admin/faults").header("Authorization", "Bearer test-token-0123456789")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"spec\":\"garbage\"}"))
                .andExpect(status().isBadRequest());
    }
}
