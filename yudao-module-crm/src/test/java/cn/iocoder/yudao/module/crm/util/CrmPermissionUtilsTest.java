package cn.iocoder.yudao.module.crm.util;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CrmPermissionUtilsTest {

    @Test
    void superAdminIsAlsoCrmAdmin() {
        Long userId = 1L;
        PermissionCommonApi permissionApi = mock(PermissionCommonApi.class);
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.CRM_ADMIN.getCode(),
                RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(true);

        try (MockedStatic<SpringUtil> springUtil = mockStatic(SpringUtil.class);
             MockedStatic<SecurityFrameworkUtils> securityUtils = mockStatic(SecurityFrameworkUtils.class)) {
            springUtil.when(() -> SpringUtil.getBean(PermissionCommonApi.class)).thenReturn(permissionApi);
            securityUtils.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(userId);

            assertTrue(CrmPermissionUtils.isCrmAdmin());
            verify(permissionApi).hasAnyRoles(userId, RoleCodeEnum.CRM_ADMIN.getCode(),
                    RoleCodeEnum.SUPER_ADMIN.getCode());
        }
    }
}
