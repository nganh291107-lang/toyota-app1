package com.car.kitkatlauncher;

import org.junit.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.Dns;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ResilientDnsTest {

    private static InetAddress ip(int... parts) throws Exception {
        byte[] b = new byte[parts.length];
        for (int i = 0; i < b.length; i++) b[i] = (byte) parts[i];
        return InetAddress.getByAddress(b);
    }

    @Test
    public void fallsBackToTheLastKnownAddress() throws Exception {
        final InetAddress google = ip(142, 250, 1, 1);
        final int[] mode = new int[1];
        Dns flaky = host -> {
            if (mode[0] == 1) throw new UnknownHostException(host);
            if (mode[0] == 2) {
                try {
                    Thread.sleep(5_000L);
                } catch (InterruptedException ignored) {
                }
            }
            return Collections.singletonList(google);
        };
        ResilientDns dns = new ResilientDns(flaky, 80L);
        assertEquals(google, dns.lookup("www.youtube.com").get(0));

        mode[0] = 1; // DNS hỏng hẳn
        assertEquals(google, dns.lookup("www.youtube.com").get(0));
        try {
            dns.lookup("chua-tung-tra.example");
            fail("tên miền lạ thì phải báo lỗi");
        } catch (UnknownHostException expected) {
            // đúng
        }

        mode[0] = 2; // DNS treo
        long t0 = System.nanoTime();
        assertEquals(google, dns.lookup("www.youtube.com").get(0));
        assertTrue((System.nanoTime() - t0) / 1_000_000L < 2_000L);
    }

    @Test
    public void triesIpv4FirstAndCapsTheList() throws Exception {
        InetAddress v6 = ip(0x20, 1, 0x48, 0x60, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1);
        List<InetAddress> sorted = ResilientDns.preferIpv4(
                Arrays.asList(v6, ip(1, 1, 1, 1), v6, ip(2, 2, 2, 2)));
        assertEquals(Arrays.asList(ip(1, 1, 1, 1), ip(2, 2, 2, 2), v6, v6), sorted);
        assertEquals(4, ResilientDns.preferIpv4(Arrays.asList(
                ip(1, 1, 1, 1), ip(1, 1, 1, 2), ip(1, 1, 1, 3), ip(1, 1, 1, 4), ip(1, 1, 1, 5))).size());
        assertEquals("mạng chỉ có IPv6 vẫn dùng được", 1, ResilientDns.preferIpv4(Collections.singletonList(v6)).size());
    }
}
