package io.agentscope.examples.flight.util;

public class StrKit {
    public static String get(String value) {
        return get(value, "");
    }

    public static String get(String value, String defValue) {
        if (value == null) {
            return defValue;
        }
        return value;
    }

    public static Object get(Object obj) {
        return obj == null ? "" : obj.toString();
    }
}
