package com.car.kitkatlauncher;

import java.security.cert.CertPath;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateFactory;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kiểm tra chứng chỉ TLS khi đồng hồ của đầu xe bị sai.
 *
 * Đầu Android đời cũ (AC8227, Android 4.2) hay bị reset giờ về năm build ROM (2016) khi mất nguồn.
 * Lúc đó mọi chứng chỉ HTTPS đều bị coi là "chưa có hiệu lực" và YouTube báo lỗi TLS.
 * Lớp này kiểm tra lại toàn bộ chuỗi chứng chỉ (chữ ký, gốc tin cậy, mục đích sử dụng)
 * theo một mốc thời gian đã được hiệu chỉnh, thay vì tắt kiểm tra.
 *
 * Chỉ dùng Java thuần để có thể chạy unit test trên máy tính.
 */
final class ClockSkewTrust {

    static final long ONE_DAY_MS = 24L * 60L * 60L * 1000L;

    private ClockSkewTrust() {
    }

    /** true nếu có ít nhất một chứng chỉ trong chuỗi hết hạn hoặc chưa có hiệu lực tại thời điểm {@code at}. */
    static boolean hasValidityProblemAt(X509Certificate[] chain, Date at) {
        if (chain == null || at == null) return false;
        for (X509Certificate c : chain) {
            if (c == null) continue;
            try {
                c.checkValidity(at);
            } catch (CertificateExpiredException | CertificateNotYetValidException e) {
                return true;
            }
        }
        return false;
    }

    /** true nếu mọi chứng chỉ trong chuỗi đều còn hiệu lực tại thời điểm {@code at}. */
    static boolean allValidAt(X509Certificate[] chain, Date at) {
        if (chain == null || chain.length == 0 || at == null) return false;
        return !hasValidityProblemAt(chain, at);
    }

    /**
     * Có nên kiểm tra lại theo giờ đã hiệu chỉnh không: chuỗi lỗi thời gian theo giờ máy,
     * nhưng hợp lệ theo giờ chuẩn, và hai mốc giờ lệch nhau hơn 1 ngày.
     */
    static boolean shouldRetryWithCorrectedTime(X509Certificate[] chain, long systemNowMs, long correctedNowMs) {
        if (Math.abs(correctedNowMs - systemNowMs) < ONE_DAY_MS) return false;
        return hasValidityProblemAt(chain, new Date(systemNowMs))
                && allValidAt(chain, new Date(correctedNowMs));
    }

    static Set<TrustAnchor> buildAnchors(X509Certificate[] issuers) {
        Set<TrustAnchor> anchors = new HashSet<>();
        if (issuers == null) return anchors;
        for (X509Certificate c : issuers) {
            if (c != null) {
                anchors.add(new TrustAnchor(c, null));
            }
        }
        return anchors;
    }

    /** Sắp chuỗi theo thứ tự lá -> trung gian dựa trên Subject/Issuer (máy chủ đôi khi gửi lộn xộn). */
    static List<X509Certificate> orderChain(X509Certificate[] chain) {
        List<X509Certificate> remaining = new ArrayList<>();
        for (X509Certificate c : chain) {
            if (c != null) remaining.add(c);
        }
        List<X509Certificate> ordered = new ArrayList<>();
        if (remaining.isEmpty()) return ordered;
        X509Certificate current = remaining.remove(0);
        ordered.add(current);
        boolean found = true;
        while (found && !remaining.isEmpty()) {
            found = false;
            for (int i = 0; i < remaining.size(); i++) {
                X509Certificate cand = remaining.get(i);
                if (cand.getSubjectX500Principal().equals(current.getIssuerX500Principal())
                        && !cand.getSubjectX500Principal().equals(current.getSubjectX500Principal())) {
                    current = remaining.remove(i);
                    ordered.add(current);
                    found = true;
                    break;
                }
            }
        }
        return ordered;
    }

    /**
     * Kiểm tra PKIX đầy đủ tại thời điểm {@code at}. Thử cả chuỗi rồi bỏ dần chứng chỉ cuối
     * (trường hợp máy chủ gửi kèm chứng chỉ gốc hoặc chứng chỉ ký chéo).
     */
    static void validateChainAt(X509Certificate[] chain, Set<TrustAnchor> anchors, Date at)
            throws CertificateException {
        if (chain == null || chain.length == 0) {
            throw new CertificateException("Chuỗi chứng chỉ rỗng");
        }
        if (anchors == null || anchors.isEmpty()) {
            throw new CertificateException("Không có chứng chỉ gốc tin cậy");
        }
        List<X509Certificate> ordered = orderChain(chain);
        Exception last = null;
        for (CertificateFactory cf : certificateFactories()) {
            for (int len = ordered.size(); len >= 1; len--) {
                try {
                    CertPath path = cf.generateCertPath(new ArrayList<>(ordered.subList(0, len)));
                    PKIXParameters params = new PKIXParameters(anchors);
                    params.setRevocationEnabled(false);
                    params.setDate(at);
                    CertPathValidator.getInstance("PKIX").validate(path, params);
                    return;
                } catch (Exception e) {
                    last = e;
                }
            }
        }
        throw new CertificateException("Kiểm tra chứng chỉ theo giờ hiệu chỉnh thất bại", last);
    }

    private static List<CertificateFactory> certificateFactories() {
        List<CertificateFactory> list = new ArrayList<>();
        // Ưu tiên BouncyCastle sẵn có trên Android (đi cùng CertPathValidator PKIX của hệ thống).
        for (String provider : Arrays.asList("BC", null)) {
            try {
                list.add(provider == null
                        ? CertificateFactory.getInstance("X.509")
                        : CertificateFactory.getInstance("X.509", provider));
            } catch (Exception ignored) {
            }
        }
        return list;
    }
}
