package com.example.poisystem;

import com.example.poisystem.util.AmapPoi;
import com.example.poisystem.util.AmapPoiClient;
import com.example.poisystem.util.PoiDataCleaner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.Collections;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PoiWorkflowIntegrationTest {

    private static final String ADMIN_TOKEN = "test-admin-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AmapPoiClient amapPoiClient;

    @Test
    void feedbackAuditCreatesPendingCrawlTask() throws Exception {
        mockMvc.perform(get("/api/banks")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));

        String feedbackBody = "{\"targetType\":1,\"targetId\":1,\"actionType\":1," +
                "\"content\":\"集成测试：营业时间有误\",\"lng\":114.057868,\"lat\":22.543099}";
        String response = mockMvc.perform(post("/api/feedback/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(feedbackBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is(0)))
                .andReturn().getResponse().getContentAsString();
        JsonNode root = objectMapper.readTree(response);
        long feedbackId = root.path("data").path("id").asLong();

        String auditBody = "{\"feedbackId\":" + feedbackId +
                ",\"status\":1,\"auditNote\":\"集成测试审核通过\"}";
        mockMvc.perform(admin(post("/api/feedback/audit"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auditBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is(0)))
                .andExpect(jsonPath("$.data.taskType", is(1)))
                .andExpect(jsonPath("$.data.triggerType", is(2)))
                .andExpect(jsonPath("$.data.feedbackId", is((int) feedbackId)));

        mockMvc.perform(admin(get("/api/crawl/tasks"))
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));
    }

    @Test
    void adminEndpointsRejectMissingToken() throws Exception {
        mockMvc.perform(get("/api/crawl/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)));

        mockMvc.perform(admin(get("/api/crawl/tasks")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)));
    }

    @Test
    void corsPreflightAllowsDockerFrontendOnBothHosts() throws Exception {
        mockMvc.perform(options("/api/feedback/submit")
                        .header("Origin", "http://127.0.0.1:8088")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://127.0.0.1:8088"));

        mockMvc.perform(options("/api/crawl/tasks")
                        .header("Origin", "http://localhost:8088")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "x-admin-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:8088"));
    }

    @Test
    void queryHotspotsAreSplitByBankAndCommunity() throws Exception {
        mockMvc.perform(get("/api/banks")
                        .param("centerLng", "114.061")
                        .param("centerLat", "22.541")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/communities")
                        .param("centerLng", "114.061")
                        .param("centerLat", "22.541")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk());

        String body = mockMvc.perform(get("/api/hotspots").param("limit", "20"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode data = objectMapper.readTree(body).path("data");
        boolean bankHotspot = false;
        boolean communityHotspot = false;
        for (JsonNode node : data) {
            if (node.path("targetType").asInt() == 1) {
                bankHotspot = true;
            }
            if (node.path("targetType").asInt() == 2) {
                communityHotspot = true;
            }
        }
        assertTrue(bankHotspot, "应记录银行查询热点");
        assertTrue(communityHotspot, "应记录小区查询热点");
    }

    @Test
    void hotspotRefreshCreatesPendingTasksWithoutCallingAmap() throws Exception {
        mockMvc.perform(get("/api/banks")
                        .param("centerLng", "114.062")
                        .param("centerLat", "22.542")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk());

        String body = mockMvc.perform(admin(post("/api/crawl/hotspots/refresh"))
                        .param("limit", "5")
                        .param("execute", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andReturn().getResponse().getContentAsString();
        JsonNode tasks = objectMapper.readTree(body).path("data");
        assertTrue(tasks.size() >= 1, "热点应生成至少一个抓取任务");
        for (JsonNode task : tasks) {
            assertEquals(3, task.path("triggerType").asInt());
            int taskType = task.path("taskType").asInt();
            assertTrue(taskType == 1 || taskType == 2);
        }
    }

    @Test
    void statsProvideBankDensityAndFieldCompleteness() throws Exception {
        mockMvc.perform(get("/api/stats/bank-density"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].total", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/stats/completeness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bank.total", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.bank.fields").isArray())
                .andExpect(jsonPath("$.data.community.fields").isArray());
    }

    @Test
    void feedbackAuditThenExecutionCompletesClosedLoop() throws Exception {
        AmapPoi poi = new AmapPoi();
        poi.setSourcePoiId("test-closed-loop-bank");
        poi.setName("闭环测试银行");
        poi.setAddress("深圳市福田区闭环测试路1号");
        poi.setLng(new BigDecimal("114.060100"));
        poi.setLat(new BigDecimal("22.540100"));
        poi.setPhone("0755-12345678");
        poi.setOpenTime("09:00-17:00");
        poi.setType("金融保险服务;银行;测试银行");
        when(amapPoiClient.search(any(BigDecimal.class), any(BigDecimal.class), anyInt(),
                anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(Collections.singletonList(poi));

        String feedbackBody = "{\"targetType\":1,\"actionType\":1," +
                "\"content\":\"闭环测试：该区域缺少银行网点\",\"lng\":114.060100,\"lat\":22.540100}";
        String feedbackResponse = mockMvc.perform(post("/api/feedback/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(feedbackBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long feedbackId = objectMapper.readTree(feedbackResponse).path("data").path("id").asLong();

        String auditBody = "{\"feedbackId\":" + feedbackId +
                ",\"status\":1,\"auditNote\":\"闭环测试：生成任务并执行\"}";
        String auditResponse = mockMvc.perform(admin(post("/api/feedback/audit"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(auditBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feedbackId", is((int) feedbackId)))
                .andReturn().getResponse().getContentAsString();
        long taskId = objectMapper.readTree(auditResponse).path("data").path("id").asLong();

        mockMvc.perform(admin(post("/api/crawl/tasks/" + taskId + "/run")))
                .andExpect(status().isOk());

        JsonNode task = null;
        for (int i = 0; i < 50; i++) {
            String taskBody = mockMvc.perform(admin(get("/api/crawl/tasks/" + taskId)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            task = objectMapper.readTree(taskBody).path("data");
            if (task.path("status").asInt() == 2) {
                break;
            }
            Thread.sleep(100);
        }
        assertNotNull(task);
        assertEquals(2, task.path("status").asInt(), "任务应执行成功");
        assertTrue(task.path("insertedCount").asInt() + task.path("updatedCount").asInt() >= 1,
                "任务应写入或更新至少一条数据");

        mockMvc.perform(get("/api/banks")
                        .param("keyword", "闭环测试银行")
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));
    }

    @Test
    void rejectsInvalidCrawlRequest() throws Exception {
        mockMvc.perform(admin(post("/api/crawl/manual"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lng\":114.06,\"lat\":22.54,\"radius\":99}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void cleansNoisyBankAndCommunityPoi() {
        AmapPoi bank = poi("中国工商银行市民中心支行", "金融保险服务;银行;中国工商银行");
        AmapPoi atm = poi("招商银行ATM", "金融保险服务;自动提款机;招商银行ATM");
        AmapPoi unrelated = poi("某科研机构", "科教文化服务;科研机构;科研机构");
        AmapPoi community = poi("天元花园C座", "商务住宅;住宅区;住宅小区");
        AmapPoi mall = poi("领展中心城-紫区", "商务住宅;住宅区;住宅小区");

        assertTrue(PoiDataCleaner.isBankPoi(bank));
        assertTrue(PoiDataCleaner.isBankPoi(atm));
        assertFalse(PoiDataCleaner.isBankPoi(unrelated));
        assertEquals("综合银行", PoiDataCleaner.bankServiceType(bank));
        assertEquals("ATM", PoiDataCleaner.bankServiceType(atm));
        assertTrue(PoiDataCleaner.isResidentialCommunity(community));
        assertFalse(PoiDataCleaner.isResidentialCommunity(mall));
    }

    @Test
    void supportsReverseNearbyQueryAndStructuredCommunityMaintenance() throws Exception {
        mockMvc.perform(get("/api/banks/1/nearby-communities")
                        .param("radius", "2000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)));

        mockMvc.perform(admin(put("/api/admin/communities/1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildYear\":2013,\"avgPrice\":110000," +
                                "\"address\":\"集成测试维护地址\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buildYear", is(2013)))
                .andExpect(jsonPath("$.data.avgPrice", is(110000)))
                .andExpect(jsonPath("$.data.address", is("集成测试维护地址")));
    }

    @Test
    void naturalLanguageSearchFallsBackToRulesWithoutAiKey() throws Exception {
        mockMvc.perform(post("/api/ai/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"查找福田区的ATM银行\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode", is("RULE_FALLBACK")))
                .andExpect(jsonPath("$.data.interpretation.type", is("bank")))
                .andExpect(jsonPath("$.data.interpretation.serviceType", is("ATM")));
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Admin-Token", ADMIN_TOKEN);
    }

    private AmapPoi poi(String name, String type) {
        AmapPoi poi = new AmapPoi();
        poi.setName(name);
        poi.setType(type);
        return poi;
    }
}
