package com.car.kitkatlauncher;

import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;

/**
 * Đổi lỗi kỹ thuật khi phát nhạc YouTube thành câu ngắn, dễ hiểu trên thanh trạng thái của xe.
 * Java thuần để chạy được unit test.
 */
final class AudioErrorText {

    /** Chứng chỉ máy chủ không hợp lệ: thử lại ngay cũng vậy, thường do ngày giờ trên xe sai. */
    private static final String[] CERTIFICATE_HINTS = new String[]{
            "certificate", "certpath", "trust anchor", "peerunverified", "chứng chỉ"
    };

    /**
     * Rớt mạng. Sóng yếu làm đứt kết nối đúng lúc bắt tay TLS thì Android bọc lỗi trong SSLException
     * ("SSL handshake aborted ... Connection reset by peer"), nên phải dò nhóm này trước nhóm TLS.
     */
    private static final String[] NETWORK_HINTS = new String[]{
            "unknownhost", "unable to resolve host", "no address associated", "host is unresolved",
            "failed to connect", "connectexception", "connection refused", "no route to host",
            "network is unreachable", "network_connection", "socketexception", "sockettimeout",
            "timeout", "timed out", "connection reset", "connection closed", "connection abort",
            "broken pipe", "i/o error during system call", "unexpected end of stream", "eofexception",
            "stream was reset", "econnreset", "etimedout", "epipe", "đứt kết nối", "lỗi mạng", "mất mạng"
    };

    private static final String[] TLS_HINTS = new String[]{
            "ssl", "tls", "handshake"
    };

    /**
     * YouTube có trả lời nhưng lúc này từ chối mọi bài: mã khách bị hạn chế, đòi đăng nhập, gọi quá nhiều. Đổi bài cũng
     * vậy; chờ một chút rồi xin mã khách mới thì lại nghe được.
     */
    private static final String[] REFUSED_HINTS = new String[]{
            "youtube từ chối", "chỉ cho nghe phút đầu", "http 403", "http 429", "http 5", "response code: 403",
            "response code: 429", "response code: 5", "visitor"
    };
    /** "Hãy đăng nhập để xác nhận bạn không phải là bot". Đòi đăng nhập để xem video riêng tư thì không tính. */
    private static final Pattern ASKS_IF_ROBOT = Pattern.compile("(^|[^a-z])(ro)?bots?([^a-z]|$)|rô-bốt");
    private static final Pattern HTTP_STATUS = Pattern.compile("(?:http|response code:) (\\d{3})");
    private static final Pattern PLAYER_CODE = Pattern.compile("error_code_([a-z_]+)");

    /** ExoPlayer gắn mã này cho mọi lỗi mở luồng, kể cả lỗi TLS, nên chỉ dùng khi không còn gì rõ hơn. */
    private static final String EXO_GENERIC_NETWORK_CODE = "error_code_io_network_connection_failed";

    private AudioErrorText() {
    }

    static boolean isCertificateProblem(String reason) {
        return containsAny(reason, CERTIFICATE_HINTS);
    }

    /** Lỗi bảo mật thật sự (chứng chỉ hoặc giao thức), không tính trường hợp rớt mạng giữa lúc bắt tay. */
    static boolean isTlsProblem(String reason) {
        String detail = withoutGenericCode(reason);
        return isCertificateProblem(reason)
                || (!containsAny(detail, NETWORK_HINTS) && containsAny(detail, TLS_HINTS));
    }

    static boolean isNetworkProblem(String reason) {
        return !isTlsProblem(reason) && containsAny(reason, NETWORK_HINTS);
    }

    /** Lỗi do kết nối (mạng hoặc TLS): chuyển sang bài khác cũng sẽ lỗi y hệt. */
    static boolean isConnectionProblem(String reason) {
        return isTlsProblem(reason) || isNetworkProblem(reason);
    }

    /** YouTube tạm từ chối, không phải lỗi của riêng bài này. */
    static boolean isYouTubeRefusing(String reason) {
        return reason != null && !isConnectionProblem(reason) && (containsAny(reason, REFUSED_HINTS)
                || asksIfRobot(reason.toLowerCase(Locale.ROOT)));
    }

    static boolean asksIfRobot(String lowerCaseReason) {
        return ASKS_IF_ROBOT.matcher(lowerCaseReason).find();
    }

    /** Chờ một chút rồi làm lại chính bài này thì có thể được. */
    static boolean isWorthWaiting(String reason) {
        return isConnectionProblem(reason) || isYouTubeRefusing(reason);
    }

    static ReconnectScheduler.Trouble troubleOf(String reason) {
        return isCertificateProblem(reason) ? ReconnectScheduler.Trouble.CERTIFICATE
                : isYouTubeRefusing(reason) ? ReconnectScheduler.Trouble.REFUSED : ReconnectScheduler.Trouble.NO_SIGNAL;
    }

    static String friendlyMessage(String reason, boolean systemClockSuspicious, long systemNowMs) {
        if (isTlsProblem(reason)) {
            if (systemClockSuspicious) {
                SimpleDateFormat f = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
                f.setTimeZone(TimeZone.getDefault());
                return "Giờ trên xe đang sai (" + f.format(new Date(systemNowMs))
                        + "). Hãy chỉnh lại ngày giờ của xe rồi thử lại";
            }
            if (isCertificateProblem(reason)) {
                return "Mạng đang chặn YouTube" + codeSuffix(reason) + ". Chạm vào đây để xem chi tiết";
            }
            return "Chưa kết nối được YouTube" + codeSuffix(reason) + ". Bấm nút phát để thử lại";
        }
        if (isNetworkProblem(reason)) {
            return "Mạng yếu" + codeSuffix(reason) + ". Bấm nút phát để thử lại";
        }
        if (isYouTubeRefusing(reason)) {
            return "YouTube đang hạn chế" + codeSuffix(reason) + ". Bấm nút phát để thử lại";
        }
        if (reason != null && (reason.startsWith("Bài này ") || reason.startsWith("Buổi phát này "))) {
            return reason + ". Chọn bài khác để nghe";
        }
        return "Không phát được bài này" + codeSuffix(reason) + ". Bấm chuyển bài hoặc chọn bài khác";
    }

    /**
     * Câu hiện trong lúc app tự nối lại; todo là việc đang làm lại, ví dụ "nối lại" hoặc "tìm lại". Dòng trạng thái
     * trên xe chỉ đủ chỗ cho khoảng 40 chữ nên câu phải ngắn, phần cần đọc nhất đứng trước.
     */
    static String reconnectMessage(String reason, boolean deviceOffline, int attempt, String todo) {
        if (deviceOffline) {
            return "Mất mạng, có mạng sẽ tự " + todo;
        }
        String head = isCertificateProblem(reason) ? "YouTube bị chặn"
                : isTlsProblem(reason) ? "YouTube ngắt nối"
                : isYouTubeRefusing(reason) ? "YouTube bận" : "Mạng yếu";
        String code = shortCode(reason);
        return head + (code.isEmpty() ? "" : " (" + code + ")") + ", " + todo + " lần " + Math.max(1, attempt);
    }

    /** Lỗi mạng kèm tên máy chủ đang gọi, vì nhiều lỗi của Android 4.x không có nội dung (getMessage() == null). */
    static final class HostException extends IOException {
        final String host;

        HostException(String host, IOException cause) {
            super(host + ": " + detail(cause), cause);
            this.host = host;
        }
    }

    /** Mô tả ngắn một lỗi gọi mạng theo kiểu ngoại lệ thật, để phân loại không phụ thuộc vào câu chữ. */
    static String describe(Throwable err) {
        if (err == null) return "";
        String where = "";
        for (Throwable t : causes(err)) {
            if (t instanceof HostException) where = ((HostException) t).host + ": ";
        }
        Throwable cert = findCertificateFailure(err);
        if (cert != null) return "Lỗi chứng chỉ " + where + detail(cert);
        List<Throwable> chain = causes(err);
        Throwable root = chain.get(chain.size() - 1);
        if (isConnectionDrop(err)) return "Lỗi mạng " + where + detail(root);
        for (Throwable t : chain) {
            if (t instanceof SSLException) return "Lỗi TLS " + where + detail(t);
        }
        return err.getMessage() != null && !err.getMessage().isEmpty() ? err.getMessage() : detail(err);
    }

    /** true nếu lỗi là rớt mạng, hết giờ chờ hoặc không tra được tên miền, kể cả khi bị bọc trong SSLException. */
    static boolean isConnectionDrop(Throwable err) {
        if (err == null || findCertificateFailure(err) != null) return false;
        for (Throwable t : causes(err)) {
            if (t instanceof UnknownHostException || t instanceof SocketException
                    || t instanceof InterruptedIOException || t instanceof EOFException) {
                return true;
            }
            if (t instanceof IOException && containsAny(t.getMessage(), NETWORK_HINTS)) {
                return true;
            }
        }
        return false;
    }

    /** Lỗi chỉ do đường truyền hoặc bắt tay TLS, gọi lại có thể được; chứng chỉ sai thì gọi lại cũng vậy. */
    static boolean isWorthRetrying(Throwable err) {
        if (isConnectionDrop(err)) return true;
        if (err == null || findCertificateFailure(err) != null) return false;
        for (Throwable t : causes(err)) {
            if (t instanceof SSLException) return true;
        }
        return false;
    }

    /** Máy chủ đưa ra chứng chỉ không hợp lệ (sai nơi cấp, sai tên miền hoặc hết hạn). */
    static boolean isCertificateFailure(Throwable err) {
        return findCertificateFailure(err) != null;
    }

    private static Throwable findCertificateFailure(Throwable err) {
        for (Throwable t : causes(err)) {
            if (t instanceof CertificateException || t instanceof CertPathValidatorException
                    || t instanceof SSLPeerUnverifiedException) {
                return t;
            }
        }
        return null;
    }

    private static List<Throwable> causes(Throwable err) {
        List<Throwable> out = new ArrayList<>();
        for (Throwable t = err; t != null && out.size() < 8 && !out.contains(t); t = t.getCause()) {
            out.add(t);
        }
        return out;
    }

    private static String detail(Throwable t) {
        String msg = t != null ? t.getMessage() : null;
        String name = t != null ? t.getClass().getSimpleName() : "";
        return msg == null || msg.trim().isEmpty() ? name : name + " " + msg.trim();
    }

    private static String codeSuffix(String reason) {
        String code = shortCode(reason);
        return code.isEmpty() ? "" : " (mã " + code + ")";
    }

    /**
     * Mã ngắn in kèm câu báo lỗi để nhìn ảnh chụp màn hình là biết hỏng ở bước nào.
     * Phần đầu: cert, dns, timeout, drop, tls. Phần sau: api = lấy link, gv = tải nhạc, yt = trang YouTube. YouTube từ
     * chối thì là limit, login hoặc số HTTP; trình phát lỗi thì là mã của trình phát, ví dụ decoder-init.
     */
    static String shortCode(String reason) {
        if (reason == null || reason.isEmpty()) return "";
        String low = reason.toLowerCase(Locale.ROOT);
        String what;
        if (isCertificateProblem(reason)) {
            what = "cert";
        } else if (low.contains("unknownhost") || low.contains("unable to resolve")
                || low.contains("no address associated") || low.contains("host is unresolved")) {
            what = "dns";
        } else if (low.contains("timeout") || low.contains("timed out") || low.contains("etimedout")) {
            what = "timeout";
        } else if (isTlsProblem(reason)) {
            what = "tls";
        } else if (isNetworkProblem(reason)) {
            what = "drop";
        } else {
            return refusalOrPlayerCode(low);
        }
        if (low.contains("googlevideo")) return what + "-gv";
        if (low.contains("youtubei")) return what + "-api";
        if (low.contains("youtube.com")) return what + "-yt";
        return what;
    }

    private static String refusalOrPlayerCode(String low) {
        Matcher http = HTTP_STATUS.matcher(low);
        if (http.find()) return "http" + http.group(1);
        if (low.contains("phút đầu") || low.contains("visitor")) return "limit";
        if (asksIfRobot(low)) return "login";
        if (low.contains("đứng im")) return "stall";
        Matcher player = PLAYER_CODE.matcher(low);
        return player.find() ? player.group(1).replace("_failed", "").replace('_', '-') : "";
    }

    private static String withoutGenericCode(String reason) {
        return reason == null ? "" : reason.toLowerCase(Locale.ROOT).replace(EXO_GENERIC_NETWORK_CODE, "");
    }

    private static boolean containsAny(String reason, String[] hints) {
        if (reason == null || reason.isEmpty()) return false;
        String low = reason.toLowerCase(Locale.ROOT);
        for (String h : hints) {
            if (low.contains(h)) return true;
        }
        return false;
    }
}
