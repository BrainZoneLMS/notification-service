package com.lms.notification.messaging;

import java.util.Map;
import java.util.UUID;

/**
 * Lớp tiện ích hỗ trợ trích xuất dữ liệu từ payload Map<String, Object> của DomainEventEnvelope.
 * Đảm bảo an toàn kiểu dữ liệu và tránh NullPointerException / ClassCastException.
 */
public final class EventPayloadHelper {

    private EventPayloadHelper() {
        // Utility class
    }

    public static String getString(Map<String, Object> map, String key) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return "";
        }
        return String.valueOf(map.get(key)).trim();
    }

    public static UUID getUuid(Map<String, Object> map, String key) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return null;
        }
        Object val = map.get(key);
        if (val instanceof UUID uuid) {
            return uuid;
        }
        try {
            return UUID.fromString(String.valueOf(val).trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static int getInt(Map<String, Object> map, String key, int defaultValue) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return defaultValue;
        }
        Object val = map.get(key);
        if (val instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    public static double getDouble(Map<String, Object> map, String key, double defaultValue) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return defaultValue;
        }
        Object val = map.get(key);
        if (val instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }
}
