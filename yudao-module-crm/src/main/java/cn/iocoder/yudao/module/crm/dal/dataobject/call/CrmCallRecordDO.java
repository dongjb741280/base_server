package cn.iocoder.yudao.module.crm.dal.dataobject.call;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

@TableName("crm_call_record")
@KeySequence("crm_call_record_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrmCallRecordDO extends BaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long tenantId;
    private Long callId;
    private Integer bizType;
    private Long bizId;
    private Long contactId;
    private Long userId;
    private String direction;
    private String phone;
    private String agentKey;
    private String agentName;
    private Boolean answered;
    private Long callTime;
    private Long answerTime;
    private Long endTime;
    private Long talkTime;
    private String recordKey;
    private String cdrJson;
    /** pending / processing / completed / failed */
    private String followUpStatus;
    private Long followUpUserId;
    private String transcriptStatus;
    private String transcript;
    private String summaryStatus;
    private String summary;
}
