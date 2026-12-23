package com.car.kitkatlauncher;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import okhttp3.Dns;

/**
 * Tra tên miền cho OkHttp bằng DNS của mạng đang dùng. Khi xe dùng mạng qua điểm phát của điện thoại, DNS thường
 * là bước hỏng đầu tiên lúc sóng yếu, và Android 4.x có thể treo hàng chục giây ở đó. Vì vậy: máy chủ nào đã tra
 * được trước đó thì dùng lại địa chỉ cũ, máy chủ lạ thì hỏi thẳng DNS công cộng.
 */
final class ResilientDns implements Dns {

    private static final int MAX_HOSTS = 48;
    /** Mỗi địa chỉ chết tốn trọn một lần chờ kết nối, nên chỉ thử vài địa chỉ đầu. */
    private static final int MAX_ADDRESSES = 4;

    private static final long FIRST_LOOKUP_WAIT_MS = 1_500L;
    private static final long LAST_CHANCE_WAIT_MS = 6_000L;

    private final Dns system;
    private final long maxWaitMs;
    private final TrustedDns.Source backup;
    private final ExecutorService worker = CarThreads.growingPool("dns-lookup", CarThreads.WAITED_FOR);
    private final Map<String, List<InetAddress>> lastGood =
            new LinkedHashMap<String, List<InetAddress>>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<InetAddress>> eldest) {
                    return size() > MAX_HOSTS;
                }
            };

    ResilientDns(Dns system, long maxWaitMs) {
        this(system, maxWaitMs, null);
    }

    /** @param backup hỏi ở đây khi DNS của mạng hỏng hoặc quá lâu mà máy chủ này chưa từng tra được; có thể null */
    ResilientDns(Dns system, long maxWaitMs, TrustedDns.Source backup) {
        this.system = system;
        this.maxWaitMs = maxWaitMs;
        this.backup = backup;
    }

    @Override
    public List<InetAddress> lookup(final String hostname) throws UnknownHostException {
        final List<InetAddress> known;
        synchronized (lastGood) {
            known = lastGood.get(hostname);
        }
        if (known == null && backup == null) return remember(hostname, system.lookup(hostname));
        Future<List<InetAddress>> fresh = worker.submit(() -> remember(hostname, system.lookup(hostname)));
        try {
            return fresh.get(known != null ? maxWaitMs : FIRST_LOOKUP_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            if (known != null) return known;
            DnsWire.Answer answer = backup.lookup(hostname);
            if (answer != null) return remember(hostname, answer.addresses);
            return waitForNetworkDns(hostname, fresh);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (known != null) return known;
            throw new UnknownHostException(hostname);
        }
    }

    private static List<InetAddress> waitForNetworkDns(String hostname, Future<List<InetAddress>> fresh)
            throws UnknownHostException {
        try {
            return fresh.get(LAST_CHANCE_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new UnknownHostException(hostname);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnknownHostException(hostname);
        }
    }

    private List<InetAddress> remember(String hostname, List<InetAddress> addresses) {
        List<InetAddress> usable = preferIpv4(addresses);
        synchronized (lastGood) {
            lastGood.put(hostname, usable);
        }
        return usable;
    }

    /** Điểm phát của điện thoại thường quảng bá IPv6 nhưng không đi được ra ngoài, nên thử IPv4 trước. */
    static List<InetAddress> preferIpv4(List<InetAddress> all) {
        List<InetAddress> out = new ArrayList<>(MAX_ADDRESSES);
        for (int pass = 0; pass < 2; pass++) {
            for (InetAddress a : all) {
                if (out.size() < MAX_ADDRESSES && (a instanceof Inet4Address) == (pass == 0)) out.add(a);
            }
        }
        return out;
    }
}
