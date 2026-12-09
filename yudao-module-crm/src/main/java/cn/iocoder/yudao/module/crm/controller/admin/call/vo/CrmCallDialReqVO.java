package cn.iocoder.yudao.module.crm.controller.admin.call.vo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CrmCallDialReqVO {
    @NotNull private Integer bizType;
    @NotNull private Long bizId;
    private Long contactId;
}
