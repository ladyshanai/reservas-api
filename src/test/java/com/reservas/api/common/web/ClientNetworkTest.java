package com.reservas.api.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientNetworkTest {

    @Test
    void anIpv4AddressCountsAlone() {
        assertThat(ClientIp.network("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ClientIp.network("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void allTheAddressesOfAnIpv6HomeCountAsOne() {
        String home = ClientIp.network("2001:db8:1:2::1");

        assertThat(ClientIp.network("2001:db8:1:2:aaaa:bbbb:cccc:dddd")).isEqualTo(home);
        assertThat(ClientIp.network("2001:db8:1:2::1%eth0")).isEqualTo(home);
        assertThat(ClientIp.network("2001:db8:1:3::1")).isNotEqualTo(home);
    }
}
