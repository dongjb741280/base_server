package cn.iocoder.yudao.module.crm.service.call;

import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallDialReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallDialRespVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.call.CrmCallRecordDO;
import cn.iocoder.yudao.module.crm.dal.mysql.call.CrmCallRecordMapper;
import cn.iocoder.yudao.module.crm.dal.dataobject.clue.CrmClueDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.util.CrmPermissionUtils;
import cn.iocoder.yudao.module.crm.service.clue.CrmClueService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.customer.CrmCustomerService;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Service
public class CrmCallIntegrationService {
    @Resource private CrmCustomerService customerService;
    @Resource private CrmContactService contactService;
    @Resource private CrmClueService clueService;
    @Resource private CrmPermissionService permissionService;
    @Resource private CrmCallRecordMapper callRecordMapper;
    @Resource private RestTemplate restTemplate;
    @Resource private ObjectMapper objectMapper;

    @Value("${yudao.crm-call.base-url:}") private String callBaseUrl;
    @Value("${yudao.crm-call.recording-base-url:http://127.0.0.1:7100/voxai-admin}") private String recordingBaseUrl;
    @Value("${yudao.crm-call.callback-secret:}") private String callbackSecret;
    @Value("${yudao.crm-call.default-agent-key:}") private String defaultAgentKey;
    @Value("${yudao.crm-call.default-agent-password:}") private String defaultAgentPassword;
    @Value("${yudao.crm-call.ws-url:}") private String callWsUrl;
    @Value("${yudao.crm-call.http-base:}") private String callHttpBase;
    @Value("${yudao.crm-call.sip-ws-url:ws://127.0.0.1:5066}") private String sipWsUrl;
    @Value("${yudao.crm-call.ai-engine-id:}") private String aiEngineId;

    public CrmCallDialRespVO dial(CrmCallDialReqVO req) {
        validateDialConfiguration();
        Long userId = getLoginUserId();
        Target target = resolve(req.getBizType(), req.getBizId(), req.getContactId(), userId);
        JsonNode loginData = loginAgent();
        List<String> sips = new ArrayList<>();
        loginData.path("sips").forEach(sip -> sips.add(sip.asText()));
        return new CrmCallDialRespVO(target.phone, defaultAgentKey, loginData.path("token").asText(), 2, 1,
                callWsUrl, callHttpBase, sips, loginData.path("sipPwd").asText(), sipWsUrl,
                TenantContextHolder.getRequiredTenantId(), userId, target.ownerUserId);
    }

    private void validateDialConfiguration() {
        List<String> missing = new ArrayList<>();
        addMissingConfiguration(missing, callBaseUrl, "yudao.crm-call.base-url");
        addMissingConfiguration(missing, defaultAgentKey, "yudao.crm-call.default-agent-key");
        addMissingConfiguration(missing, defaultAgentPassword, "yudao.crm-call.default-agent-password");
        addMissingConfiguration(missing, callWsUrl, "yudao.crm-call.ws-url");
        addMissingConfiguration(missing, callHttpBase, "yudao.crm-call.http-base");
        if (!missing.isEmpty()) {
            throw new IllegalStateException("CRM 呼叫服务配置不完整，缺少配置项: " + String.join(", ", missing));
        }
    }

    private static void addMissingConfiguration(List<String> missing, String value, String property) {
        if (!StringUtils.hasText(value)) {
            missing.add(property);
        }
    }

    private JsonNode loginAgent() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(defaultAgentPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder passwordHash = new StringBuilder();
            for (byte value : hash) passwordHash.append(String.format("%02x", value));
            java.util.Map<String, Object> request = new java.util.HashMap<>();
            request.put("agentKey", defaultAgentKey); request.put("passwd", passwordHash.toString());
            request.put("loginType", 2); request.put("workType", 1); request.put("forceLogin", false);
            JsonNode response = objectMapper.valueToTree(restTemplate.postForObject(callBaseUrl + "/index/login", request, Object.class));
            if (response.path("code").asInt(-1) != 0 || !StringUtils.hasText(response.path("data").path("token").asText())) {
                throw new IllegalStateException(response.path("message").asText("坐席登录失败"));
            }
            return response.path("data");
        } catch (IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("无法登录呼叫中心坐席", error);
        }
    }

    public List<CrmCallRecordDO> list(Integer bizType, Long bizId) {
        Long userId = getLoginUserId();
        requireReadPermission(bizType, bizId, userId);
        return callRecordMapper.selectListByBiz(TenantContextHolder.getTenantId(), bizType, bizId);
    }

    public List<CrmCallRecordDO> listContact(Long contactId) {
        CrmContactDO contact = contactService.getContact(contactId);
        if (contact == null) throw new IllegalArgumentException("联系人不存在");
        requireReadPermission(CrmBizTypeEnum.CRM_CONTACT.getType(), contactId, getLoginUserId());
        return callRecordMapper.selectListByBiz(TenantContextHolder.getRequiredTenantId(), CrmBizTypeEnum.CRM_CONTACT.getType(), contactId);
    }

    public List<CrmCallRecordDO> pendingFollowUps() {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long userId = getLoginUserId();
        return callRecordMapper.selectPendingFollowUps(tenantId, userId);
    }

    public CrmCallRecordDO updateFollowUp(Long id, String status) {
        CrmCallRecordDO record = callRecordMapper.selectById(id);
        if (record == null || !TenantContextHolder.getRequiredTenantId().equals(record.getTenantId())) {
            throw new IllegalArgumentException("通话记录不存在");
        }
        Long userId = getLoginUserId();
        requireReadPermission(record.getBizType(), record.getBizId(), userId);
        if (!CrmPermissionUtils.isCrmAdmin() && record.getFollowUpUserId() != null
                && !record.getFollowUpUserId().equals(userId)) {
            throw new IllegalArgumentException("只能处理分配给自己的回访任务");
        }
        if (!"processing".equals(status) && !"completed".equals(status) && !"failed".equals(status)) {
            throw new IllegalArgumentException("不支持的回访状态");
        }
        record.setFollowUpStatus(status);
        if ("processing".equals(status)) record.setFollowUpUserId(userId);
        callRecordMapper.updateById(record);
        return record;
    }

    public String recording(Long id) {
        CrmCallRecordDO record = requireReadableRecord(id);
        if (!StringUtils.hasText(record.getRecordKey())) return null;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-CRM-Callback-Secret", callbackSecret);
            ResponseEntity<String> recordingResponse = restTemplate.exchange(
                    recordingBaseUrl + "/config/crmCallRecording/" + record.getCallId(), HttpMethod.GET,
                    new HttpEntity<>(headers), String.class);
            String response = recordingResponse.getBody();
            return objectMapper.readTree(response).path("data").asText();
        } catch (Exception error) {
            throw new IllegalStateException("无法获取通话录音", error);
        }
    }

    public JsonNode aiEngineConfig() {
        if (!StringUtils.hasText(aiEngineId)) throw new IllegalStateException("未配置 CRM AI 引擎 ID");
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-CRM-Callback-Secret", callbackSecret);
        ResponseEntity<String> response = restTemplate.exchange(
                recordingBaseUrl + "/config/crmCallRecording/engine/" + aiEngineId,
                HttpMethod.GET, new HttpEntity<>(headers), String.class);
        JsonNode data = objectMapper.readTree(response.getBody()).path("data");
        if (data.isMissingNode() || !StringUtils.hasText(data.path("aiParams").asText())) {
            throw new IllegalStateException("AI 引擎未配置 aiParams");
        }
        return objectMapper.readTree(data.path("aiParams").asText());
    }

    public byte[] recordingBytes(Long id) {
        CrmCallRecordDO record = requireReadableRecord(id);
        if (!StringUtils.hasText(record.getRecordKey())) return null;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-CRM-Callback-Secret", callbackSecret);
            ResponseEntity<byte[]> response = restTemplate.exchange(
                    recordingBaseUrl + "/config/crmCallRecording/download/" + record.getCallId(),
                    HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
            return response.getBody();
        } catch (Exception error) {
            throw new IllegalStateException("无法读取通话录音", error);
        }
    }

    public CrmCallRecordDO requireReadableRecord(Long id) {
        CrmCallRecordDO record = callRecordMapper.selectById(id);
        if (record == null || !TenantContextHolder.getRequiredTenantId().equals(record.getTenantId())) {
            throw new IllegalArgumentException("通话记录不存在");
        }
        requireReadPermission(record.getBizType(), record.getBizId(), getLoginUserId());
        return record;
    }

    @Transactional(rollbackFor = Exception.class)
    public void acceptCdr(String body) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        Long callId = longValue(root, "callId");
        if (callId == null) throw new IllegalArgumentException("callId required");
        JsonNode data = root.path("followData");
        if (data.isTextual()) data = objectMapper.readTree(data.asText());
        Integer bizType = data.path("crmBizType").isInt() ? data.path("crmBizType").asInt() : null;
        Long bizId = longValue(data, "crmBizId");
        Long tenantId = longValue(data, "crmTenantId");
        if (bizType == null || bizId == null || tenantId == null) return;
        if (callRecordMapper.selectByCallId(tenantId, callId) != null) return;
        String direction = text(root, "direction");
        String phone = text(root, "direction").equalsIgnoreCase("INBOUND") ? text(root, "caller") : text(root, "called");
        CrmCallRecordDO record = new CrmCallRecordDO();
        record.setTenantId(tenantId); record.setCallId(callId); record.setBizType(bizType); record.setBizId(bizId);
        record.setContactId(longValue(data, "crmContactId"));
        record.setUserId(longValue(data, "crmUserId")); record.setDirection(direction); record.setPhone(phone);
        record.setAgentKey(text(root, "agentKey")); record.setAgentName(text(root, "agentName"));
        record.setAnswered(root.path("talkTime").asLong(0) > 0);
        record.setCallTime(longValue(root, "callTime")); record.setAnswerTime(longValue(root, "answerTime"));
        record.setEndTime(longValue(root, "endTime")); record.setTalkTime(longValue(root, "talkTime"));
        record.setRecordKey(text(root, "record")); record.setCdrJson(body);
        record.setFollowUpStatus("pending");
        Long ownerUserId = longValue(data, "crmOwnerUserId");
        record.setFollowUpUserId(ownerUserId != null ? ownerUserId : longValue(data, "crmUserId"));
        record.setTranscriptStatus("pending");
        record.setSummaryStatus("pending");
        if (record.getContactId() != null && CrmBizTypeEnum.CRM_CUSTOMER.getType().equals(bizType)) {
            CrmContactDO contact = contactService.getContact(record.getContactId());
            if (contact == null || !bizId.equals(contact.getCustomerId())) record.setContactId(null);
        }
        callRecordMapper.insert(record);
    }

    private Target resolve(Integer bizType, Long bizId, Long contactId, Long userId) {
        if (CrmBizTypeEnum.CRM_CUSTOMER.getType().equals(bizType)) {
            requireReadPermission(bizType, bizId, userId);
            if (contactId != null) {
                CrmContactDO contact = contactService.getContact(contactId);
                if (contact == null || !bizId.equals(contact.getCustomerId())) throw new IllegalArgumentException("联系人不属于该客户");
                requireReadPermission(CrmBizTypeEnum.CRM_CONTACT.getType(), contactId, userId);
                return new Target(first(contact.getMobile(), contact.getTelephone()), contact.getOwnerUserId());
            }
            CrmCustomerDO customer = customerService.getCustomer(bizId);
            if (customer == null) throw new IllegalArgumentException("客户不存在");
            return new Target(first(customer.getMobile(), customer.getTelephone()), customer.getOwnerUserId());
        }
        if (CrmBizTypeEnum.CRM_CONTACT.getType().equals(bizType)) {
            CrmContactDO contact = contactService.getContact(bizId);
            if (contact == null) throw new IllegalArgumentException("联系人不存在");
            requireReadPermission(CrmBizTypeEnum.CRM_CONTACT.getType(), bizId, userId);
            return new Target(first(contact.getMobile(), contact.getTelephone()), contact.getOwnerUserId());
        }
        if (CrmBizTypeEnum.CRM_CLUE.getType().equals(bizType)) {
            requireReadPermission(bizType, bizId, userId);
            CrmClueDO clue = clueService.getClue(bizId);
            if (clue == null) throw new IllegalArgumentException("线索不存在");
            return new Target(first(clue.getMobile(), clue.getTelephone()), clue.getOwnerUserId());
        }
        throw new IllegalArgumentException("暂不支持该 CRM 业务类型");
    }

    public BatchTarget resolveBatchTarget(Integer bizType, Long bizId, Long contactId) {
        Target target = resolve(bizType, bizId, contactId, getLoginUserId());
        String name = "CRM-" + bizType + "-" + bizId;
        if (CrmBizTypeEnum.CRM_CUSTOMER.getType().equals(bizType)) {
            CrmCustomerDO customer = customerService.getCustomer(bizId);
            if (customer != null && StringUtils.hasText(customer.getName())) name = customer.getName();
        } else if (CrmBizTypeEnum.CRM_CONTACT.getType().equals(bizType)) {
            CrmContactDO contact = contactService.getContact(bizId);
            if (contact != null && StringUtils.hasText(contact.getName())) name = contact.getName();
        } else if (CrmBizTypeEnum.CRM_CLUE.getType().equals(bizType)) {
            CrmClueDO clue = clueService.getClue(bizId);
            if (clue != null && StringUtils.hasText(clue.getName())) name = clue.getName();
        }
        return new BatchTarget(bizType, bizId, contactId, target.phone, name, target.ownerUserId);
    }

    public static class BatchTarget {
        private final Integer bizType; private final Long bizId; private final Long contactId;
        private final String phone; private final String name; private final Long ownerUserId;
        BatchTarget(Integer bizType, Long bizId, Long contactId, String phone, String name, Long ownerUserId) {
            this.bizType = bizType; this.bizId = bizId; this.contactId = contactId;
            this.phone = phone; this.name = name; this.ownerUserId = ownerUserId;
        }
        public Integer getBizType() { return bizType; }
        public Long getBizId() { return bizId; }
        public Long getContactId() { return contactId; }
        public String getPhone() { return phone; }
        public String getName() { return name; }
        public Long getOwnerUserId() { return ownerUserId; }
    }

    private void requireReadPermission(Integer bizType, Long bizId, Long userId) {
        if (CrmPermissionUtils.isCrmAdmin()) {
            return;
        }
        List<CrmPermissionDO> permissions = permissionService.getPermissionListByBiz(bizType, bizId);
        if (!hasReadPermission(permissions, userId)) {
            throw new IllegalArgumentException("无 CRM 记录查看权限");
        }
    }

    static boolean hasReadPermission(List<CrmPermissionDO> permissions, Long userId) {
        if (permissions == null || userId == null) {
            return false;
        }
        return permissions.stream().filter(java.util.Objects::nonNull).anyMatch(permission ->
                userId.equals(permission.getUserId())
                        && (CrmPermissionLevelEnum.OWNER.getLevel().equals(permission.getLevel())
                        || CrmPermissionLevelEnum.WRITE.getLevel().equals(permission.getLevel())
                        || CrmPermissionLevelEnum.READ.getLevel().equals(permission.getLevel())));
    }

    private static String first(String a, String b) { String phone = StringUtils.hasText(a) ? a : b; if (!StringUtils.hasText(phone)) throw new IllegalArgumentException("CRM 记录没有可拨打号码"); return phone; }
    private static Long longValue(JsonNode node, String name) { try { return node.path(name).isNumber() ? node.path(name).longValue() : Long.valueOf(node.path(name).asText()); } catch (Exception ignored) { return null; } }
    private static String text(JsonNode node, String name) { return node.path(name).asText(""); }
    private static class Target {
        final String phone;
        final Long ownerUserId;
        Target(String phone, Long ownerUserId) { this.phone = phone; this.ownerUserId = ownerUserId; }
    }
}
