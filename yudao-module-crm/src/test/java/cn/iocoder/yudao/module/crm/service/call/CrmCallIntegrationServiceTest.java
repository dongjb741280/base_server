package cn.iocoder.yudao.module.crm.service.call;

import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class CrmCallIntegrationServiceTest {

    @Test
    void dialReportsMissingConfigurationProperties() {
        CrmCallIntegrationService service = new CrmCallIntegrationService();

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> service.dial(null));

        assertThat(exception.getMessage())
                .contains("yudao.crm-call.base-url")
                .contains("yudao.crm-call.default-agent-key")
                .contains("yudao.crm-call.default-agent-password")
                .contains("yudao.crm-call.ws-url")
                .contains("yudao.crm-call.http-base");
    }

    @Test
    void ownerAndWritePermissionsAlsoAllowReadAccess() {
        Long userId = 7L;

        assertTrue(CrmCallIntegrationService.hasReadPermission(
                Arrays.asList(permission(userId, CrmPermissionLevelEnum.OWNER),
                        permission(userId, CrmPermissionLevelEnum.WRITE)), userId));
        assertTrue(CrmCallIntegrationService.hasReadPermission(
                Arrays.asList(permission(userId, CrmPermissionLevelEnum.READ)), userId));
    }

    @Test
    void permissionForAnotherUserDoesNotGrantReadAccess() {
        assertFalse(CrmCallIntegrationService.hasReadPermission(
                Arrays.asList(permission(8L, CrmPermissionLevelEnum.OWNER)), 7L));
    }

    private static CrmPermissionDO permission(Long userId, CrmPermissionLevelEnum level) {
        CrmPermissionDO permission = new CrmPermissionDO();
        permission.setUserId(userId);
        permission.setLevel(level.getLevel());
        return permission;
    }
}
