package cn.iocoder.yudao.module.crm.controller.admin.call;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallDialReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallDialRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.call.vo.CrmCallBatchReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.call.CrmCallRecordDO;
import cn.iocoder.yudao.module.crm.service.call.CrmCallIntegrationService;
import cn.iocoder.yudao.module.crm.service.call.CrmCallAiService;
import cn.iocoder.yudao.module.crm.service.call.CrmCallBatchService;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - CRM 呼叫集成")
@RestController
@RequestMapping("/crm/call")
public class CrmCallController {
    @Resource private CrmCallIntegrationService callService;
    @Resource private CrmCallAiService callAiService;
    @Resource private CrmCallBatchService callBatchService;
    @Value("${yudao.crm-call.callback-secret:}") private String callbackSecret;
    @PostMapping("/dial")
    @Operation(summary = "从 CRM 业务记录发起外呼")
    public CommonResult<CrmCallDialRespVO> dial(@Valid @RequestBody CrmCallDialReqVO req) {
        return success(callService.dial(req));
    }

    @GetMapping("/records")
    @Operation(summary = "查询业务记录通话历史")
    public CommonResult<List<CrmCallRecordDO>> records(@RequestParam Integer bizType, @RequestParam Long bizId) {
        return success(bizType.equals(cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum.CRM_CONTACT.getType())
                ? callService.listContact(bizId) : callService.list(bizType, bizId));
    }

    @GetMapping("/recording/{id}")
    @Operation(summary = "获取通话录音地址")
    public CommonResult<String> recording(@PathVariable Long id) { return success(callService.recording(id)); }

    @GetMapping("/follow-ups/pending")
    @Operation(summary = "查询当前用户待处理回访")
    public CommonResult<List<CrmCallRecordDO>> pendingFollowUps() { return success(callService.pendingFollowUps()); }

    @PutMapping("/records/{id}/follow-up-status")
    @Operation(summary = "更新通话回访处理状态")
    public CommonResult<CrmCallRecordDO> updateFollowUp(@PathVariable Long id, @RequestParam String status) {
        return success(callService.updateFollowUp(id, status));
    }

    @PostMapping("/records/{id}/analyze")
    @Operation(summary = "对通话录音执行 AI 转写和摘要")
    public CommonResult<CrmCallRecordDO> analyze(@PathVariable Long id) {
        return success(callAiService.analyze(id));
    }

    @PostMapping("/batch")
    @Operation(summary = "创建并启动 CRM 批量回访任务")
    public CommonResult<List<Long>> batch(@Valid @RequestBody CrmCallBatchReqVO request) {
        return success(callBatchService.createAndStart(request));
    }

    @PostMapping("/cdr-callback")
    @PermitAll
    @TenantIgnore // Call center callback has no CRM tenant context; tenantId is validated from the signed payload.
    @Operation(summary = "接收呼叫中心话单回调")
    public ResponseEntity<Void> cdrCallback(@RequestHeader(value = "X-CRM-Callback-Secret", required = false) String secret,
                                            @RequestBody String body) throws Exception {
        if (!org.springframework.util.StringUtils.hasText(callbackSecret) || !callbackSecret.equals(secret)) return ResponseEntity.status(401).build();
        callService.acceptCdr(body);
        return ResponseEntity.ok().build();
    }
}
