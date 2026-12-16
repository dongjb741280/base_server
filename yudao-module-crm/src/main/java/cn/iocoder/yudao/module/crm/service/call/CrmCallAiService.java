package cn.iocoder.yudao.module.crm.service.call;

import cn.iocoder.yudao.module.crm.dal.dataobject.call.CrmCallRecordDO;
import cn.iocoder.yudao.module.crm.dal.mysql.call.CrmCallRecordMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class CrmCallAiService {

    @Resource private CrmCallRecordMapper callRecordMapper;
    @Resource private CrmCallIntegrationService callIntegrationService;
    @Resource private RestTemplate restTemplate;
    @Resource private ObjectMapper objectMapper;

    @Value("${yudao.crm-call.ai-analysis-url:}") private String analysisUrl;
    @Value("${yudao.crm-call.ai-api-key:}") private String apiKey;

    public CrmCallRecordDO analyze(Long id) {
        CrmCallRecordDO record = callIntegrationService.requireReadableRecord(id);
        if (!StringUtils.hasText(record.getRecordKey())) {
            throw new IllegalStateException("通话没有可分析的录音");
        }
        if (!StringUtils.hasText(analysisUrl)) {
            throw new IllegalStateException("未配置 CRM_CALL_AI_ANALYSIS_URL");
        }
        record.setTranscriptStatus("processing");
        record.setSummaryStatus("processing");
        callRecordMapper.updateById(record);
        try {
            String recordingUrl = callIntegrationService.recording(id);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("callId", String.valueOf(record.getCallId()));
            body.put("recordingUrl", recordingUrl);
            body.put("language", "zh-CN");
            body.put("summary", true);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(apiKey)) headers.setBearerAuth(apiKey);
            String response = restTemplate.postForObject(analysisUrl, new HttpEntity<>(body, headers), String.class);
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.has("data") ? root.path("data") : root;
            String transcript = data.path("transcript").asText("");
            String summary = data.path("summary").asText("");
            if (!StringUtils.hasText(transcript)) throw new IllegalStateException("AI 服务未返回 transcript");
            record.setTranscript(transcript);
            record.setTranscriptStatus("completed");
            record.setSummary(summary);
            record.setSummaryStatus(StringUtils.hasText(summary) ? "completed" : "failed");
            callRecordMapper.updateById(record);
            return record;
        } catch (Exception error) {
            record.setTranscriptStatus("failed");
            record.setSummaryStatus("failed");
            callRecordMapper.updateById(record);
            throw new IllegalStateException("AI 转写和摘要生成失败", error);
        }
    }
}
