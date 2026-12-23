package com.car.kitkatlauncher;

import java.io.UnsupportedEncodingException;
import java.math.BigInteger;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okio.ByteString;

/**
 * Reads what a shared Google Maps link says about its place.
 *
 * Links shared from the Google Maps phone apps carry the place name and its feature id
 * ("q=...&ftid=0xCELL:0xCID" or "/maps/place/.../data=...!1s0xCELL:0xCID") but no coordinates. The web page behind
 * such a link is centred on wherever Google guesses the caller's IP address to be (often a different province), so
 * nothing on that page may be used as the destination. Google's small "embed a map" page, asked for the same
 * feature id, states the place's own name, address and coordinates.
 */
final class GoogleMapsLink {

    /** One place as stated by Google. */
    static final class Place {
        final String featureId;
        final String name;
        final String address;
        final double lat;
        final double lon;

        Place(String featureId, String name, String address, double lat, double lon) {
            this.featureId = featureId;
            this.name = name;
            this.address = address;
            this.lat = lat;
            this.lon = lon;
        }
    }

    /** How far from {@link #approximateArea} a place may lie and still be believed to be the linked one. */
    static final double AREA_RADIUS_M = 20_000.0;

    private static final String EMBED_URL = "https://www.google.com/maps/embed?pb=";
    private static final double[] VIETNAM_CENTRE = {16.0, 107.8};

    private static final Pattern FEATURE_ID = Pattern.compile(
            "(?:!1s|[?&]ftid=)(0x[0-9a-f]{1,16})(?::|%3a)(0x[0-9a-f]{1,16})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CID = Pattern.compile("[?&]cid=(\\d{1,20})(?=[&#]|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACE_ID = Pattern.compile(
            "(?:place_id(?::|%3a|=))(ChIJ[0-9A-Za-z_-]{23})", Pattern.CASE_INSENSITIVE);

    private static final String JS_STRING = "\"([^\"\\\\]*(?:\\\\.[^\"\\\\]*)*)\"";
    /** [["0xCELL:0xCID","full title",[lat,lon],"cid"],"name",["address line",...] */
    private static final Pattern EMBED_PLACE = Pattern.compile(
            "\\[\\[\"(0x[0-9a-f]{1,16}:0x[0-9a-f]{1,16})\"," + JS_STRING
                    + ",\\[(-?\\d{1,3}(?:\\.\\d+)?),(-?\\d{1,3}(?:\\.\\d+)?)\\](?:,\"[^\"]*\")?\\]"
                    + "(?:," + JS_STRING + "(?:,\\[(\"[^\\]]*\")\\])?)?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern JS_STRING_ITEM = Pattern.compile(JS_STRING);

    private static final Pattern PLUS_CODE = Pattern.compile(
            "(?:^|[\\s,(])([23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,3})(?=$|[\\s,)])",
            Pattern.CASE_INSENSITIVE);
    /** "12 Lương Ngọc Quyến", "Ngõ 5", "Đ. Dốc", "QL37"...: an address rather than the name of a place. */
    private static final Pattern STREET_ADDRESS = Pattern.compile(
            "^(?:\\d|(?:số|ngõ|ngách|hẻm|kiệt|đường|đ\\.|phố|tổ|thôn|xóm|ấp|km|quốc lộ|tỉnh lộ|ql|tl|đt)(?=[\\s.\\d]|$))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private GoogleMapsLink() {
    }

    /**
     * The place's feature id ("0xcell:0xcid"), or "" when the link has none. Links that only carry a cid give
     * "0x0:0xcid". In a directions link the last stop is the destination, so the last id wins.
     */
    static String extractFeatureId(String url) {
        if (url == null) return "";
        String found = "";
        Matcher m = FEATURE_ID.matcher(url);
        while (m.find()) {
            if (parseHex(m.group(2)) != 0L) {
                found = (m.group(1) + ":" + m.group(2)).toLowerCase(Locale.ROOT);
            }
        }
        if (!found.isEmpty()) return found;

        Matcher pid = PLACE_ID.matcher(url);
        if (pid.find()) {
            String fromPlaceId = featureIdFromPlaceId(pid.group(1));
            if (!fromPlaceId.isEmpty()) return fromPlaceId;
        }
        Matcher cid = CID.matcher(url);
        if (cid.find()) {
            BigInteger value = new BigInteger(cid.group(1));
            if (value.signum() > 0 && value.bitLength() <= 64) {
                return "0x0:0x" + value.toString(16);
            }
        }
        return "";
    }

    /** "ChIJ..." place ids hold the same two numbers, little-endian, in base64. */
    private static String featureIdFromPlaceId(String placeId) {
        ByteString raw = ByteString.decodeBase64(placeId);
        if (raw == null || raw.size() < 20 || raw.getByte(2) != 0x09 || raw.getByte(11) != 0x11) return "";
        long cell = 0L;
        long cid = 0L;
        for (int i = 7; i >= 0; i--) {
            cell = (cell << 8) | (raw.getByte(3 + i) & 0xFFL);
            cid = (cid << 8) | (raw.getByte(12 + i) & 0xFFL);
        }
        return cid == 0L ? "" : "0x" + Long.toHexString(cell) + ":0x" + Long.toHexString(cid);
    }

    static boolean sameFeature(String a, String b) {
        long cidA = parseHex(a.substring(a.indexOf(':') + 1));
        return cidA != 0L && cidA == parseHex(b.substring(b.indexOf(':') + 1));
    }

    private static long parseHex(String hex) {
        try {
            return new BigInteger(hex.substring(2), 16).longValue();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static final int[][] S2_POS_TO_IJ = {{0, 1, 3, 2}, {0, 2, 3, 1}, {3, 2, 0, 1}, {3, 1, 0, 2}};
    private static final int[] S2_POS_TO_ORIENTATION = {1, 0, 0, 3};

    /**
     * The region a feature id belongs to: its first half is an S2 cell id. Measured against real places the cell is
     * 0-9 km off for shops and streets and up to 36 km off for bare Plus Codes, so this only says which area to look
     * in. It is NOT a destination.
     */
    static double[] approximateArea(String featureId) {
        if (featureId == null || featureId.indexOf(':') < 3) return null;
        long cell = parseHex(featureId.substring(0, featureId.indexOf(':')));
        int face = (int) (cell >>> 61);
        int trailingZeros = Long.numberOfTrailingZeros(cell);
        if (cell == 0L || face > 5 || trailingZeros > 60 || (trailingZeros & 1) != 0) return null;

        int level = 30 - trailingZeros / 2;
        int i = 0;
        int j = 0;
        int orientation = face & 1;
        for (int k = 0; k < level; k++) {
            int pos = (int) ((cell >>> (59 - 2 * k)) & 3L);
            int ij = S2_POS_TO_IJ[orientation][pos];
            i = (i << 1) | (ij >> 1);
            j = (j << 1) | (ij & 1);
            orientation ^= S2_POS_TO_ORIENTATION[pos];
        }
        double size = (double) (1L << level);
        double u = s2Project((i + 0.5) / size);
        double v = s2Project((j + 0.5) / size);
        double x;
        double y;
        double z;
        switch (face) {
            case 0: x = 1; y = u; z = v; break;
            case 1: x = -u; y = 1; z = v; break;
            case 2: x = -u; y = -v; z = 1; break;
            case 3: x = -1; y = -v; z = -u; break;
            case 4: x = v; y = -1; z = -u; break;
            default: x = v; y = u; z = -1; break;
        }
        return new double[]{
                Math.toDegrees(Math.atan2(z, Math.sqrt(x * x + y * y))),
                Math.toDegrees(Math.atan2(y, x))};
    }

    private static double s2Project(double s) {
        return s >= 0.5 ? (4.0 * s * s - 1.0) / 3.0 : (1.0 - 4.0 * (1.0 - s) * (1.0 - s)) / 3.0;
    }

    /** Embed page for one feature id. Google answers for the id itself; the map centre passed here does not matter. */
    static String embedUrlForFeature(String featureId) {
        return EMBED_URL + "!1m17" + embedCamera(approximateArea(featureId))
                + "!3m2!1m1!1s" + featureId.replace(":", "%3A") + EMBED_TAIL;
    }

    /** Embed page for the words of a link that has no feature id, looked up around {@code near}. */
    static String embedUrlForText(String placeText, double[] near) {
        String text = placeText.replace('!', ' ').replace('*', ' ').trim();
        try {
            return EMBED_URL + "!1m16" + embedCamera(near)
                    + "!2m1!1s" + URLEncoder.encode(text, "UTF-8").replace("+", "%20") + EMBED_TAIL;
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final String EMBED_TAIL = "!5e0!3m2!1svi!2s!4v1700000000000!5m2!1svi!2s";

    private static String embedCamera(double[] centre) {
        double[] c = centre != null ? centre : VIETNAM_CENTRE;
        return String.format(Locale.US,
                "!1m12!1m3!1d%d!2d%.6f!3d%.6f!2m3!1f0!2f0!3f0!3m2!1i1024!2i768!4f13.1",
                centre != null ? 30000 : 3000000, c[1], c[0]);
    }

    /**
     * The place an embed page is about, or null when Google named none or offered a list of candidates.
     * The page's own map centre is deliberately never returned.
     */
    static Place parseEmbedPage(String html) {
        if (html == null) return null;
        Place only = null;
        Matcher m = EMBED_PLACE.matcher(html);
        while (m.find()) {
            double lat = Double.parseDouble(m.group(3));
            double lon = Double.parseDouble(m.group(4));
            if (!RouteResolver.isValidCoordinate(lat, lon)) continue;
            String featureId = m.group(1).toLowerCase(Locale.ROOT);
            if (only != null) {
                if (sameFeature(only.featureId, featureId)) continue;
                return null;
            }
            String title = unescapeJs(m.group(2));
            String name = m.group(5) != null ? unescapeJs(m.group(5)).trim() : "";
            String address = m.group(6) != null ? joinJsStrings(m.group(6)) : "";
            if (name.isEmpty()) {
                String[] split = splitNameAndAddress(title);
                name = split[0];
                if (address.isEmpty()) address = split[1];
            }
            only = new Place(featureId, name, address, lat, lon);
        }
        return only;
    }

    private static String joinJsStrings(String items) {
        StringBuilder sb = new StringBuilder();
        Matcher m = JS_STRING_ITEM.matcher(items);
        while (m.find()) {
            String part = unescapeJs(m.group(1)).trim();
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(part);
        }
        return sb.toString();
    }

    private static String unescapeJs(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                sb.append(c);
                continue;
            }
            char e = s.charAt(++i);
            int digits = e == 'u' ? 4 : (e == 'x' ? 2 : 0);
            if (digits > 0 && isHex(s, i + 1, digits)) {
                sb.append((char) Integer.parseInt(s.substring(i + 1, i + 1 + digits), 16));
                i += digits;
            } else if (e == 'n' || e == 'r' || e == 't') {
                sb.append(' ');
            } else {
                sb.append(e);
            }
        }
        return sb.toString();
    }

    private static boolean isHex(String s, int from, int count) {
        if (from + count > s.length()) return false;
        for (int i = from; i < from + count; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    /**
     * Exact spot from a Plus Code in the link's text ("HV53+92W, Đ. Dốc, Tích Lương"). Short codes only make sense
     * near a reference point, which {@code area} provides. The same short code repeats about every 100 km, so a hit
     * far from the area means the area was too vague to tell which one is meant, and nothing is returned.
     */
    static double[] coordinatesFromPlusCode(String placeText, double[] area) {
        String code = findPlusCode(placeText);
        if (code.isEmpty()) return null;
        if (code.indexOf('+') == 8) return RouteResolver.decodePlusCode(code, 0.0, 0.0, false);
        if (area == null) return null;
        double[] spot = RouteResolver.decodePlusCode(code, area[0], area[1], true);
        return spot != null && RouteResolver.distanceMeters(area[0], area[1], spot[0], spot[1])
                <= AREA_RADIUS_M ? spot : null;
    }

    static String findPlusCode(String placeText) {
        if (placeText == null) return "";
        Matcher m = PLUS_CODE.matcher(placeText);
        return m.find() ? m.group(1).toUpperCase(Locale.US) : "";
    }

    /** Splits "Tên, địa chỉ" (or "HV53+92W Tên, địa chỉ"). Plain street addresses are kept whole as the name. */
    static String[] splitNameAndAddress(String placeText) {
        String text = placeText == null ? ""
                : Normalizer.normalize(placeText, Normalizer.Form.NFC).replaceAll("\\s+", " ").trim();
        String body = text;
        Matcher m = PLUS_CODE.matcher(text);
        if (m.find() && m.start(1) == 0) {
            String rest = text.substring(m.end(1)).replaceFirst("^[\\s,]+", "");
            if (rest.indexOf(',') > 0) body = rest;
        }
        int comma = body.indexOf(',');
        if (comma <= 0 || STREET_ADDRESS.matcher(body).find()) return new String[]{body, ""};
        return new String[]{body.substring(0, comma).trim(), body.substring(comma + 1).trim()};
    }

    /** True when every word of the linked place's name also appears in the candidate's name. */
    static boolean carriesSameName(String linkedName, String candidateName) {
        Set<String> have = new HashSet<>(Arrays.asList(words(candidateName)));
        boolean any = false;
        for (String w : words(linkedName)) {
            if (w.isEmpty()) continue;
            if (!have.contains(w)) return false;
            any = true;
        }
        return any;
    }

    private static String[] words(String s) {
        return RouteResolver.foldVietnamese(s).split("[^\\p{L}\\p{N}]+");
    }
}
