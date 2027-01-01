package org.json;

import com.google.gson.*;
import java.util.*;
import java.lang.reflect.Array;

/** Test-only org.json value adapter backed by the cached Gson JSON parser. */
final class JSONSupport {
    static Object parse(String text) {
        try { return fromJson(JsonParser.parseString(text)); }
        catch (RuntimeException error) { throw new JSONException("Invalid JSON", error); }
    }
    static Object fromJson(JsonElement value) {
        if (value == null || value.isJsonNull()) return JSONObject.NULL;
        if (value.isJsonObject()) {
            JSONObject result = new JSONObject();
            for (Map.Entry<String,JsonElement> entry : value.getAsJsonObject().entrySet())
                result.values.put(entry.getKey(), fromJson(entry.getValue()));
            return result;
        }
        if (value.isJsonArray()) {
            JSONArray result = new JSONArray();
            for (JsonElement element : value.getAsJsonArray()) result.values.add(fromJson(element));
            return result;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (primitive.isString()) return primitive.getAsString();
        return primitive.getAsNumber();
    }
    static Object wrap(Object value) {
        if (value == null || value == JSONObject.NULL) return JSONObject.NULL;
        if (value instanceof JSONObject || value instanceof JSONArray || value instanceof String || value instanceof Boolean) return value;
        if (value instanceof Number) { valid((Number)value); return value; }
        if (value instanceof Map) return new JSONObject((Map<?,?>)value);
        if (value instanceof Collection) return new JSONArray((Collection<?>)value);
        if (value.getClass().isArray()) {
            JSONArray result = new JSONArray();
            for (int i=0;i<Array.getLength(value);i++) result.put(Array.get(value,i));
            return result;
        }
        return String.valueOf(value);
    }
    static void valid(Number number) {
        if ((number instanceof Double && !Double.isFinite(number.doubleValue())) ||
            (number instanceof Float && !Float.isFinite(number.floatValue()))) throw new JSONException("Non-finite JSON number");
    }
    static String numberToString(Number number) {
        valid(number);
        String result = number.toString();
        if (result.indexOf('.') > 0 && result.indexOf('e') < 0 && result.indexOf('E') < 0) {
            while (result.endsWith("0")) result=result.substring(0,result.length()-1);
            if (result.endsWith(".")) result=result.substring(0,result.length()-1);
        }
        return result;
    }
    static String stringify(Object value) {
        if (value == null || value == JSONObject.NULL) return "null";
        if (value instanceof JSONObject) {
            StringJoiner result = new StringJoiner(",", "{", "}");
            for (Map.Entry<String,Object> entry : ((JSONObject)value).values.entrySet())
                result.add(new Gson().toJson(entry.getKey())+":"+stringify(entry.getValue()));
            return result.toString();
        }
        if (value instanceof JSONArray) {
            StringJoiner result = new StringJoiner(",", "[", "]");
            for (Object item : ((JSONArray)value).values) result.add(stringify(item));
            return result.toString();
        }
        if (value instanceof Number) return numberToString((Number)value);
        if (value instanceof Boolean) return value.toString();
        return new GsonBuilder().disableHtmlEscaping().create().toJson(String.valueOf(value));
    }
    static Number number(Object value) {
        if (value instanceof Number) return (Number)value;
        try { return Double.valueOf(String.valueOf(value)); }
        catch (RuntimeException error) { throw new JSONException("Expected number: "+value,error); }
    }
    static boolean bool(Object value) {
        if (Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value))) return true;
        if (Boolean.FALSE.equals(value) || "false".equalsIgnoreCase(String.valueOf(value))) return false;
        throw new JSONException("Expected boolean: "+value);
    }
    private JSONSupport() {}
}
