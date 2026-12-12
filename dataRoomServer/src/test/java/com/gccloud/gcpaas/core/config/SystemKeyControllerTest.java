package com.gccloud.gcpaas.core.config;

import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.sys.SystemKeyController;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SystemKeyControllerTest {
    @Test
    void returnsOnlyConfiguredPublicKeyAtApplicationPath() throws Exception {
        var config = new DataRoomConfig();
        config.setPublicKey("configured-public-key");
        config.setPrivateKey("private-value");
        var result = MockMvcBuilders.standaloneSetup(new SystemKeyController(config)).build()
                .perform(get("/dataRoom/sys/publicKey"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("configured-public-key")).andReturn();
        assertFalse(result.getResponse().getContentAsString().contains("private-value"));
    }

}
