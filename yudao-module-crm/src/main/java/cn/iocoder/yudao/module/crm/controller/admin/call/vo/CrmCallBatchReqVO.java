package cn.iocoder.yudao.module.crm.controller.admin.call.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class CrmCallBatchReqVO {
    private String name;
    @NotEmpty private List<@Valid Target> targets;

    @Data
    public static class Target {
        @NotNull private Integer bizType;
        @NotNull private Long bizId;
        private Long contactId;
    }
}
