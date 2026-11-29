package com.hotrecharge.app.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.hotrecharge.app.model.PurchaseState;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Maps HOT v3 RechargeResponse to a result. HOT does not document the rechargeData keys for ZESA tokens/units,
 * so unmatched entries are copied into the message. Confirm the keys after the first live ZESA purchase.
 */
final class ProviderResultAdapter {
    private static final Pattern TOKEN = Pattern.compile("(?<!\\d)(\\d{4}[ -]?){4}\\d{4}(?!\\d)");
    private static final Set<String> BALANCE_KEYS = Set.of("initialbalance", "finalbalance");

    HotV3Client.Result fromRecharge(JsonNode wire) {
        JsonNode successful = field(wire, "successful");
        if (successful == null || !successful.isBoolean())
            return unknown("HOT's reply could not be read. Check status before buying again.");
        String id = text(field(wire, "rechargeId"));
        String message = text(field(wire, "message"));

        if (!successful.asBoolean())
            return new HotV3Client.Result(PurchaseState.CONFIRMED_FAILURE, id, null, null, null,
                message != null ? message : "HOT declined this purchase.");
        if (id == null) return unknown("HOT reported success without a reference. Check status before buying again.");

        Map<String, String> data = data(field(wire, "rechargeData"));
        String token = byKey(data, k -> k.contains("token") && !k.contains("refresh"));
        if (token == null) token = byPattern(data.values(), message);
        String units = byKey(data, k -> k.contains("kwh") || k.contains("units"));
        String pin = byKey(data, k -> k.equals("pin") || k.contains("voucher"));

        String summary = message != null ? message : "Purchase confirmed.";
        if (token == null && pin == null) {
            String details = details(data);
            if (!details.isEmpty()) summary = summary + " " + details;
        }
        return new HotV3Client.Result(PurchaseState.CONFIRMED_SUCCESS, id, clean(token), pin, units, summary);
    }

    HotV3Client.Result fromLookup(JsonNode wire, com.fasterxml.jackson.databind.ObjectMapper mapper) {
        String raw = text(field(wire, "rawData"));
        if (raw == null) return unknown("HOT has no final result for this purchase yet.");
        try {
            return fromRecharge(mapper.readTree(raw));
        } catch (Exception e) {
            return unknown("HOT's status reply could not be read. Check again later.");
        }
    }

    private static HotV3Client.Result unknown(String message) {
        return new HotV3Client.Result(PurchaseState.UNKNOWN, null, null, null, null, message);
    }

    /** HOT's docs mix camelCase and PascalCase. */
    private static JsonNode field(JsonNode node, String name) {
        if (node == null || !node.isObject()) return null;
        for (var it = node.fields(); it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().equalsIgnoreCase(name)) return e.getValue().isNull() ? null : e.getValue();
        }
        return null;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) return null;
        String s = node.isValueNode() ? node.asText() : node.toString();
        return s.isBlank() ? null : s.trim();
    }

    private static Map<String, String> data(JsonNode node) {
        Map<String, String> out = new LinkedHashMap<>();
        if (node != null && node.isObject())
            node.fields().forEachRemaining(e -> { String v = text(e.getValue()); if (v != null) out.put(e.getKey(), v); });
        return out;
    }

    private static String byKey(Map<String, String> data, java.util.function.Predicate<String> match) {
        for (var e : data.entrySet()) if (match.test(e.getKey().toLowerCase(Locale.ROOT))) return e.getValue();
        return null;
    }

    private static String byPattern(Collection<String> values, String message) {
        List<String> all = new ArrayList<>(values);
        if (message != null) all.add(message);
        for (String v : all) {
            var m = TOKEN.matcher(v);
            if (m.find()) return m.group();
        }
        return null;
    }

    private static String clean(String token) {
        return token == null ? null : token.replaceAll("[^0-9]", "").replaceAll("(\\d{4})(?=\\d)", "$1 ");
    }

    private static String details(Map<String, String> data) {
        StringBuilder sb = new StringBuilder();
        for (var e : data.entrySet()) {
            if (BALANCE_KEYS.contains(e.getKey().toLowerCase(Locale.ROOT))) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append(": ").append(e.getValue());
        }
        return sb.toString();
    }
}
