package com.ddf.boot.capableadmin.infra.util;

import com.ddf.boot.common.core.helper.SpringContextHolder;
import net.dreamlu.mica.ip2region.core.Ip2regionSearcher;
import net.dreamlu.mica.ip2region.core.IpInfo;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class CapableAdminUtilsTest {

    @Test
    void getAddressByIpShouldReturnNullWhenSearcherBeanUnavailable() {
        try (MockedStatic<SpringContextHolder> mockedStatic = Mockito.mockStatic(SpringContextHolder.class)) {
            mockedStatic.when(() -> SpringContextHolder.getBean(Ip2regionSearcher.class))
                    .thenThrow(new IllegalStateException("no spring context"));

            String address = CapableAdminUtils.getAddressByIp("127.0.0.1");

            Assertions.assertNull(address);
        }
    }

    @Test
    void getAddressByIpShouldReturnResolvedAddressWhenSearcherAvailable() {
        Ip2regionSearcher searcher = Mockito.mock(Ip2regionSearcher.class);
        IpInfo ipInfo = Mockito.mock(IpInfo.class);
        Mockito.when(searcher.memorySearch("127.0.0.1")).thenReturn(ipInfo);
        Mockito.when(ipInfo.getAddress()).thenReturn("本地");
        try (MockedStatic<SpringContextHolder> mockedStatic = Mockito.mockStatic(SpringContextHolder.class)) {
            mockedStatic.when(() -> SpringContextHolder.getBean(Ip2regionSearcher.class)).thenReturn(searcher);

            String address = CapableAdminUtils.getAddressByIp("127.0.0.1");

            Assertions.assertEquals("本地", address);
        }
    }
}
