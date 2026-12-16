package cn.iocoder.yudao.module.crm.controller.admin.call.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class CrmCallDialRespVO {
    private String phone;
    private String agentKey;
    private String token;
    private Integer loginType;
    private Integer workType;
    private String callWsUrl;
    private String callHttpBase;
    private List<String> sips;
    private String sipPwd;
    private String sipWsUrl;
    private Long tenantId;
    private Long userId;
    private Long ownerUserId;
}
