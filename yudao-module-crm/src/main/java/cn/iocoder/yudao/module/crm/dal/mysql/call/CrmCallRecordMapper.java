package cn.iocoder.yudao.module.crm.dal.mysql.call;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.crm.dal.dataobject.call.CrmCallRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CrmCallRecordMapper extends BaseMapperX<CrmCallRecordDO> {
    default List<CrmCallRecordDO> selectPendingFollowUps(Long tenantId, Long userId) {
        return selectList(new LambdaQueryWrapperX<CrmCallRecordDO>()
                .eq(CrmCallRecordDO::getTenantId, tenantId)
                .eq(CrmCallRecordDO::getFollowUpStatus, "pending")
                .eq(CrmCallRecordDO::getFollowUpUserId, userId)
                .orderByAsc(CrmCallRecordDO::getCallTime));
    }
    default CrmCallRecordDO selectByCallId(Long tenantId, Long callId) {
        return selectOne(new LambdaQueryWrapperX<CrmCallRecordDO>()
                .eq(CrmCallRecordDO::getTenantId, tenantId).eq(CrmCallRecordDO::getCallId, callId));
    }
    default List<CrmCallRecordDO> selectListByBiz(Long tenantId, Integer bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<CrmCallRecordDO>()
                .eq(CrmCallRecordDO::getTenantId, tenantId).eq(CrmCallRecordDO::getBizType, bizType)
                .eq(CrmCallRecordDO::getBizId, bizId).orderByDesc(CrmCallRecordDO::getCallTime));
    }
}
