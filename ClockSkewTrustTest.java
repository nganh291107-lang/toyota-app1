package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Đầu xe bị reset giờ về 2016: chứng chỉ phải được kiểm tra lại theo giờ chuẩn,
 * nhưng vẫn phải từ chối chuỗi không thuộc gốc tin cậy.
 */
public class ClockSkewTrustTest {

    private static final String ROOT_PEM =
            "-----BEGIN CERTIFICATE-----\n" +
            "MIIBfjCCASSgAwIBAgIUJ3M5CVQHl8EHoa/6ZAjX3YjHKv4wCgYIKoZIzj0EAwIw\n" +
            "KzERMA8GA1UECgwIQ2FyIFRlc3QxFjAUBgNVBAMMDUNhciBUZXN0IFJvb3QwHhcN\n" +
            "MjUwMTAxMDAwMDAwWhcNNDAwMTAxMDAwMDAwWjArMREwDwYDVQQKDAhDYXIgVGVz\n" +
            "dDEWMBQGA1UEAwwNQ2FyIFRlc3QgUm9vdDBZMBMGByqGSM49AgEGCCqGSM49AwEH\n" +
            "A0IABAXU5FncF0US5muKzcKyoJSaWkBALGKx83KrxsZzpimakPcaML34Pzi9Ew7z\n" +
            "hFr8BCwhtIGUN169cbIfmzERLd6jJjAkMBIGA1UdEwEB/wQIMAYBAf8CAQEwDgYD\n" +
            "VR0PAQH/BAQDAgGGMAoGCCqGSM49BAMCA0gAMEUCIAOdZEXJ/WE87zPJcfhTOEeX\n" +
            "WBmaFgFOTODRsOxAaEiMAiEAy4rdysB0DayF8yTqwAcVttwqLjC6HPEO3OI4X/DI\n" +
            "HmE=\n" +
            "-----END CERTIFICATE-----\n";

    private static final String INTER_PEM =
            "-----BEGIN CERTIFICATE-----\n" +
            "MIIBhzCCASygAwIBAgIURM1G4GPxUFJ3ANcblerZ5x9QRzUwCgYIKoZIzj0EAwIw\n" +
            "KzERMA8GA1UECgwIQ2FyIFRlc3QxFjAUBgNVBAMMDUNhciBUZXN0IFJvb3QwHhcN\n" +
            "MjUwNjAxMDAwMDAwWhcNMzUwMTAxMDAwMDAwWjAzMREwDwYDVQQKDAhDYXIgVGVz\n" +
            "dDEeMBwGA1UEAwwVQ2FyIFRlc3QgSW50ZXJtZWRpYXRlMFkwEwYHKoZIzj0CAQYI\n" +
            "KoZIzj0DAQcDQgAElk8d9EBNRkALeXQz29x5W/wmKkOv4cwhJU5zh0ioablktNDB\n" +
            "g56uiCaz2h6bSVw/d3kFoz5AXFP6PP0rrRMaO6MmMCQwEgYDVR0TAQH/BAgwBgEB\n" +
            "/wIBADAOBgNVHQ8BAf8EBAMCAYYwCgYIKoZIzj0EAwIDSQAwRgIhAKA2qaj0IF/k\n" +
            "FhkmyvZelHRpIkPTwAAx7Jlc+i84X6BNAiEApmcWbAnV3quAuBARi9jLswKBUR9d\n" +
            "R6Ypblhf2fL3fGY=\n" +
            "-----END CERTIFICATE-----\n";

    private static final String LEAF_PEM =
            "-----BEGIN CERTIFICATE-----\n" +
            "MIIBvDCCAWOgAwIBAgIUfqyaBrrhXnNJ1lOBeTfb0Z5X2RcwCgYIKoZIzj0EAwIw\n" +
            "MzERMA8GA1UECgwIQ2FyIFRlc3QxHjAcBgNVBAMMFUNhciBUZXN0IEludGVybWVk\n" +
            "aWF0ZTAeFw0yNjEwMDEwMDAwMDBaFw0yNzAzMDEwMDAwMDBaMDIxETAPBgNVBAoM\n" +
            "CENhciBUZXN0MR0wGwYDVQQDDBRycjEuZ29vZ2xldmlkZW8udGVzdDBZMBMGByqG\n" +
            "SM49AgEGCCqGSM49AwEHA0IABBM9Uoa6Kg6ElRUP9ciDti6vTsJrWEQSXg/gFZ/W\n" +
            "ZhFivwpIk/Zj5bS4sMbV4Fzcnh35hH5KbMZ31/IhSLmyGRijVjBUMAwGA1UdEwEB\n" +
            "/wQCMAAwDgYDVR0PAQH/BAQDAgeAMBMGA1UdJQQMMAoGCCsGAQUFBwMBMB8GA1Ud\n" +
            "EQQYMBaCFHJyMS5nb29nbGV2aWRlby50ZXN0MAoGCCqGSM49BAMCA0cAMEQCIFf5\n" +
            "4YvDVqHzKGeZf4774wFmZv/ydckRqHeH3R7z7hd3AiBn5VPeky73vAdIxCyLDSoF\n" +
            "3SKp4XRd+zo7s1mjQgT1zA==\n" +
            "-----END CERTIFICATE-----\n";

    private static final String OTHER_ROOT_PEM =
            "-----BEGIN CERTIFICATE-----\n" +
            "MIIBdzCCAR6gAwIBAgIUZamV5eQUwjlC8aPwRQG3YJY9jR8wCgYIKoZIzj0EAwIw\n" +
            "KDERMA8GA1UECgwIQ2FyIFRlc3QxEzARBgNVBAMMCk90aGVyIFJvb3QwHhcNMjUw\n" +
            "MTAxMDAwMDAwWhcNNDAwMTAxMDAwMDAwWjAoMREwDwYDVQQKDAhDYXIgVGVzdDET\n" +
            "MBEGA1UEAwwKT3RoZXIgUm9vdDBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABI9J\n" +
            "49XcJy+TtGbkHSoZYQGJhzVQQzJxVIjNxD9ccYDfB1kay2BzzVs8CnOogtqpxx+C\n" +
            "AzeBm0sv6ooHloNwqDOjJjAkMBIGA1UdEwEB/wQIMAYBAf8CAQEwDgYDVR0PAQH/\n" +
            "BAQDAgGGMAoGCCqGSM49BAMCA0cAMEQCIBDD8pPhHWuhKLXi9rfu75U8x72KzMeF\n" +
            "+4wgZwTP3TcsAiAH/1mlopHPDm/CRfGbs2Fz9RxfQLTRrtghvNer7EsokQ==\n" +
            "-----END CERTIFICATE-----\n";

    private static X509Certificate cert(String pem) throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(
                new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
    }

    private static long utc(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m - 1, d, 12, 0, 0);
        return c.getTimeInMillis();
    }

    private static final long ROM_CLOCK_2016 = utc(2016, 8, 31);
    private static final long REAL_NOW = utc(2026, 12, 19);

    @Test
    public void detectsClockProblemOnlyWhenCorrectedTimeFixesIt() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM), cert(INTER_PEM)};
        assertTrue(ClockSkewTrust.hasValidityProblemAt(chain, new Date(ROM_CLOCK_2016)));
        assertTrue(ClockSkewTrust.allValidAt(chain, new Date(REAL_NOW)));
        assertTrue(ClockSkewTrust.shouldRetryWithCorrectedTime(chain, ROM_CLOCK_2016, REAL_NOW));
        // Giờ máy đúng: không được kiểm tra lại theo giờ khác.
        assertFalse(ClockSkewTrust.shouldRetryWithCorrectedTime(chain, REAL_NOW, REAL_NOW + 1000L));
        // Chứng chỉ thật sự hết hạn (năm 2030): giờ hiệu chỉnh cũng không cứu được.
        assertFalse(ClockSkewTrust.shouldRetryWithCorrectedTime(chain, ROM_CLOCK_2016, utc(2030, 1, 1)));
    }

    @Test
    public void validatesChainAtCorrectedTime() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM), cert(INTER_PEM)};
        Set<TrustAnchor> anchors = ClockSkewTrust.buildAnchors(new X509Certificate[]{cert(ROOT_PEM)});
        ClockSkewTrust.validateChainAt(chain, anchors, new Date(REAL_NOW));
    }

    @Test
    public void acceptsUnorderedChainThatAlsoContainsTheRoot() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM), cert(ROOT_PEM), cert(INTER_PEM)};
        List<X509Certificate> ordered = ClockSkewTrust.orderChain(chain);
        assertEquals(3, ordered.size());
        assertEquals(cert(INTER_PEM), ordered.get(1));
        Set<TrustAnchor> anchors = ClockSkewTrust.buildAnchors(new X509Certificate[]{cert(ROOT_PEM)});
        ClockSkewTrust.validateChainAt(chain, anchors, new Date(REAL_NOW));
    }

    @Test
    public void rejectsChainFromUntrustedRoot() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM), cert(INTER_PEM)};
        Set<TrustAnchor> anchors = ClockSkewTrust.buildAnchors(new X509Certificate[]{cert(OTHER_ROOT_PEM)});
        try {
            ClockSkewTrust.validateChainAt(chain, anchors, new Date(REAL_NOW));
            fail("Chuỗi không thuộc gốc tin cậy phải bị từ chối");
        } catch (CertificateException expected) {
        }
    }

    @Test
    public void rejectsChainAtWrongTimeEvenWithTrustedRoot() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM), cert(INTER_PEM)};
        Set<TrustAnchor> anchors = ClockSkewTrust.buildAnchors(new X509Certificate[]{cert(ROOT_PEM)});
        try {
            ClockSkewTrust.validateChainAt(chain, anchors, new Date(ROM_CLOCK_2016));
            fail("Theo giờ 2016 chuỗi chưa có hiệu lực, phải bị từ chối");
        } catch (CertificateException expected) {
        }
    }

    @Test
    public void rejectsLeafWithoutIntermediate() throws Exception {
        X509Certificate[] chain = {cert(LEAF_PEM)};
        Set<TrustAnchor> anchors = ClockSkewTrust.buildAnchors(new X509Certificate[]{cert(ROOT_PEM)});
        try {
            ClockSkewTrust.validateChainAt(chain, anchors, new Date(REAL_NOW));
            fail("Thiếu chứng chỉ trung gian thì không được chấp nhận");
        } catch (CertificateException expected) {
        }
    }

    @Test
    public void fallbackPlausibleTimeCoversMidDec2026Certs() throws Exception {
        assertTrue(TlsHelper.MIN_PLAUSIBLE_TIME_MS >= utc(2026, 12, 19));
        X509Certificate[] chain = {cert(LEAF_PEM), cert(INTER_PEM)};
        // Even with ROM reset to 2016 before HTTP/GPS sync, MIN_PLAUSIBLE_TIME_MS enables TLS retry
        assertTrue(ClockSkewTrust.shouldRetryWithCorrectedTime(
                chain, ROM_CLOCK_2016, TlsHelper.MIN_PLAUSIBLE_TIME_MS));
    }
}
