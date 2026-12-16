package cn.iocoder.yudao.module.crm.service.call;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallBatchReqVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Service
public class CrmCallBatchService {
    @Resource private CrmCallIntegrationService integrationService;
    @Resource private RestTemplate restTemplate;
    @Resource private ObjectMapper objectMapper;

    @Value("${yudao.crm-call.recording-base-url:http://127.0.0.1:7100/voxai-admin}") private String adminBaseUrl;
    @Value("${yudao.crm-call.admin-username:admin}") private String adminUsername;
    @Value("${yudao.crm-call.admin-password:12345678}") private String adminPassword;
    @Value("${yudao.crm-call.batch-source-id:0}") private Long sourceId;
    @Value("${yudao.crm-call.batch-fallback-group-id:0}") private Long fallbackGroupId;
    @Value("${yudao.crm-call.batch-number-pool-id:0}") private Long numberPoolId;
    @Value("${yudao.crm-call.batch-display-number:}") private String displayNumber;
    @Value("${yudao.crm-call.batch-owner-agent-map:{}}") private String ownerAgentMapJson;

    public List<Long> createAndStart(CrmCallBatchReqVO request) {
        validateConfiguration();
        if (request.getTargets().size() > 5000) throw new IllegalArgumentException("单次批量外呼最多 5000 条");
        Map<Long, Long> ownerAgents = parseOwnerAgents();
        Map<Long, List<CrmCallIntegrationService.BatchTarget>> groups = new LinkedHashMap<>();
        for (CrmCallBatchReqVO.Target item : request.getTargets()) {
            CrmCallIntegrationService.BatchTarget target = integrationService.resolveBatchTarget(
                    item.getBizType(), item.getBizId(), item.getContactId());
            groups.computeIfAbsent(target.getOwnerUserId() == null ? 0L : target.getOwnerUserId(), key -> new ArrayList<>()).add(target);
        }
        List<Long> taskIds = new ArrayList<>();
        for (Map.Entry<Long, List<CrmCallIntegrationService.BatchTarget>> group : groups.entrySet()) {
            Long agentId = ownerAgents.get(group.getKey());
            long taskId = createTask(request.getName(), group.getKey(), agentId);
            importContacts(taskId, group.getValue());
            startTask(taskId);
            taskIds.add(taskId);
        }
        return taskIds;
    }

    private long createTask(String requestedName, Long ownerUserId, Long agentId) {
        Map<String, Object> body = new LinkedHashMap<>();
        String baseName = StringUtils.hasText(requestedName) ? requestedName : "CRM 自动回访";
        body.put("name", baseName + "-" + ownerUserId + "-" + LocalDate.now());
        body.put("callStartTime", "08:00:00"); body.put("callEndTime", "21:00:00");
        body.put("closeTime", LocalDate.now().plusDays(7).atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toEpochSecond());
        body.put("sourceId", sourceId); body.put("transferType", agentId == null ? "group" : "agent");
        body.put("transferId", agentId == null ? fallbackGroupId : agentId);
        body.put("displayNumber", displayNumber); body.put("numberPoolId", numberPoolId);
        body.put("callRounds", 3); body.put("retryInterval", 300); body.put("cruiseType", "predictive");
        body.put("concurrency", 5); body.put("afterCallDuration", 30); body.put("callTimeout", 45);
        long id = data(exchange("/config/task", HttpMethod.POST, body)).path("id").asLong();
        if (id <= 0) throw new IllegalStateException("呼叫中心未返回有效任务 ID");
        return id;
    }

    private void importContacts(long taskId, List<CrmCallIntegrationService.BatchTarget> targets) {
        for (int from = 0; from < targets.size(); from += 500) {
            List<Map<String, Object>> contacts = new ArrayList<>();
            for (CrmCallIntegrationService.BatchTarget target : targets.subList(from, Math.min(from + 500, targets.size()))) {
                Map<String, Object> custom = new LinkedHashMap<>();
                custom.put("crmBizType", target.getBizType()); custom.put("crmBizId", target.getBizId());
                custom.put("crmContactId", target.getContactId()); custom.put("crmOwnerUserId", target.getOwnerUserId());
                custom.put("crmUserId", getLoginUserId()); custom.put("crmTenantId", TenantContextHolder.getRequiredTenantId());
                Map<String, Object> contact = new LinkedHashMap<>();
                contact.put("name", target.getName()); contact.put("phone", target.getPhone());
                contact.put("uuid", "crm-" + target.getBizType() + "-" + target.getBizId() + "-" + (target.getContactId() == null ? 0 : target.getContactId()));
                try { contact.put("customData", objectMapper.writeValueAsString(custom)); }
                catch (Exception error) { throw new IllegalStateException("无法生成 CRM 名单上下文", error); }
                contacts.add(contact);
            }
            exchange("/config/task/" + taskId + "/contact/import", HttpMethod.POST, Collections.singletonMap("contacts", contacts));
        }
    }

    private void startTask(long taskId) {
        JsonNode task = data(exchange("/config/task/" + taskId, HttpMethod.GET, null));
        Map<String, Object> command = new LinkedHashMap<>();
        command.put("action", "start"); command.put("commandId", UUID.randomUUID().toString());
        command.put("version", task.path("version").asLong());
        exchange("/config/task/" + taskId + "/command", HttpMethod.POST, command);
    }

    private JsonNode exchange(String path, HttpMethod method, Object body) {
        HttpHeaders headers = new HttpHeaders(); headers.setContentType(MediaType.APPLICATION_JSON);
        String basic = Base64.getEncoder().encodeToString((adminUsername + ":" + adminPassword).getBytes(StandardCharsets.UTF_8));
        headers.set(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        ResponseEntity<String> response = restTemplate.exchange(adminBaseUrl + path, method, new HttpEntity<>(body, headers), String.class);
        try {
            JsonNode root = objectMapper.readTree(response.getBody());
            if (!response.getStatusCode().is2xxSuccessful() || root.path("code").asInt(-1) != 0) {
                throw new IllegalStateException(root.path("message").asText("呼叫中心拒绝批量任务操作"));
            }
            return root;
        } catch (IllegalStateException error) { throw error; }
        catch (Exception error) { throw new IllegalStateException("呼叫中心批量任务响应无效", error); }
    }

    private JsonNode data(JsonNode root) { return root.path("data"); }
    private Map<Long, Long> parseOwnerAgents() {
        try { return objectMapper.readValue(ownerAgentMapJson, new TypeReference<Map<Long, Long>>() {}); }
        catch (Exception error) { throw new IllegalStateException("CRM_CALL_BATCH_OWNER_AGENT_MAP 格式错误", error); }
    }
    private void validateConfiguration() {
        if (sourceId == null || sourceId <= 0 || fallbackGroupId == null || fallbackGroupId <= 0 || numberPoolId == null || numberPoolId <= 0) {
            throw new IllegalStateException("批量外呼未配置数据源、兜底技能组或号码池");
        }
    }
}
