package dev.irmahs.leaderboard.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientAddressTest {

    private static String from(String cloudflare) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.70.1.1");
        if (cloudflare != null) {
            request.addHeader(ClientAddress.CLOUDFLARE_HEADER, cloudflare);
        }
        return ClientAddress.of(request);
    }

    @Test
    void isTheVisitorsFromCloudflareOrElseTheConnections() {
        assertThat(from(" 203.0.113.1 ")).isEqualTo("203.0.113.1");
        assertThat(from(null)).isEqualTo("172.70.1.1");
        assertThat(from("")).isEqualTo("172.70.1.1");
        assertThat(from("1".repeat(46))).isEqualTo("172.70.1.1");
    }

    @Test
    void ipv6AddressesOfOneNetworkAreOneVisitor() {
        String visitor = from("2001:db8:1:2::1");

        assertThat(from("2001:db8:1:2:ffff:ffff:ffff:ffff")).isEqualTo(visitor);
        assertThat(from("2001:0DB8:0001:0002:0:0:0:9")).isEqualTo(visitor);
        assertThat(from("2001:db8:1:3::1")).isNotEqualTo(visitor);
    }

    @ParameterizedTest
    @CsvSource({"::ffff:203.0.113.1, 203.0.113.1", "1:2:3, 1:2:3", "not:an:address, not:an:address"})
    void anIpv4AddressWrittenAsIpv6IsTheIpv4OneAndAnythingElseStaysAsItIs(String sent, String address) {
        assertThat(from(sent)).isEqualTo(address);
    }
}
