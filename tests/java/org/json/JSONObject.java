package org.json;

import java.util.*;

/**
 * Test-only compatibility facade for this editor's org.json calls. Parsing uses
 * Gson; Android's org.json and the desktop org.json dependency remain unchanged.
 */
public class JSONObject {
    public static final Object NULL = new Object() {
        @Override public boolean equals(Object value) { return value == null || value == this; }
        @Override public int hashCode() { return 0; }
        @Override public String toString() { return "null"; }
    };
    final LinkedHashMap<String,Object> values = new LinkedHashMap<>();
    public JSONObject() {}
    public JSONObject(String text) {
        Object parsed=JSONSupport.parse(text);
        if (!(parsed instanceof JSONObject)) throw new JSONException("Expected JSON object");
        values.putAll(((JSONObject)parsed).values);
    }
    public JSONObject(Map<?,?> map) {
        for (Map.Entry<?,?> entry : map.entrySet()) {
            if (entry.getKey()==null) throw new JSONException("Null object key");
            values.put(String.valueOf(entry.getKey()),JSONSupport.wrap(entry.getValue()));
        }
    }
    public JSONObject(JSONObject other, String[] names) {
        for (String name:names) if(other.has(name)) values.put(name,other.opt(name));
    }
    public int length() { return values.size(); }
    public boolean has(String key) { return values.containsKey(key); }
    public boolean isNull(String key) { Object value=values.get(key);return value==null || value==NULL; }
    public Object opt(String key) { return values.get(key); }
    public Object get(String key) {
        if(!has(key)) throw new JSONException("Missing key: "+key);
        return values.get(key);
    }
    public JSONObject put(String key,Object value) {
        if(key==null) throw new JSONException("Null object key");
        if(value==null) values.remove(key);else values.put(key,JSONSupport.wrap(value));return this;
    }
    public JSONObject put(String key,boolean value) { return put(key,Boolean.valueOf(value)); }
    public JSONObject put(String key,int value) { return put(key,Integer.valueOf(value)); }
    public JSONObject put(String key,long value) { return put(key,Long.valueOf(value)); }
    public JSONObject put(String key,double value) { return put(key,Double.valueOf(value)); }
    public JSONObject putOpt(String key,Object value) { if(key!=null && value!=null) put(key,value);return this; }
    public Object remove(String key) { return values.remove(key); }
    public Iterator<String> keys() { return values.keySet().iterator(); }
    public Set<String> keySet() { return values.keySet(); }
    public JSONArray names() { return values.isEmpty()?null:new JSONArray(values.keySet()); }
    public String getString(String key) { Object value=get(key);if(value instanceof String)return (String)value;throw new JSONException("Expected string: "+key); }
    public String optString(String key) { return optString(key,""); }
    public String optString(String key,String fallback) { Object value=opt(key);return value==null || value==NULL?fallback:String.valueOf(value); }
    public int getInt(String key) { return JSONSupport.number(get(key)).intValue(); }
    public int optInt(String key) { return optInt(key,0); }
    public int optInt(String key,int fallback) { try{return JSONSupport.number(get(key)).intValue();}catch(RuntimeException error){return fallback;} }
    public long getLong(String key) { return JSONSupport.number(get(key)).longValue(); }
    public long optLong(String key) { return optLong(key,0); }
    public long optLong(String key,long fallback) { try{return JSONSupport.number(get(key)).longValue();}catch(RuntimeException error){return fallback;} }
    public double getDouble(String key) { return JSONSupport.number(get(key)).doubleValue(); }
    public double optDouble(String key) { return optDouble(key,Double.NaN); }
    public double optDouble(String key,double fallback) { try{return JSONSupport.number(get(key)).doubleValue();}catch(RuntimeException error){return fallback;} }
    public boolean getBoolean(String key) { return JSONSupport.bool(get(key)); }
    public boolean optBoolean(String key) { return optBoolean(key,false); }
    public boolean optBoolean(String key,boolean fallback) { try{return JSONSupport.bool(get(key));}catch(RuntimeException error){return fallback;} }
    public JSONObject getJSONObject(String key) { Object value=get(key);if(value instanceof JSONObject)return (JSONObject)value;throw new JSONException("Expected object: "+key); }
    public JSONObject optJSONObject(String key) { Object value=opt(key);return value instanceof JSONObject?(JSONObject)value:null; }
    public JSONArray getJSONArray(String key) { Object value=get(key);if(value instanceof JSONArray)return (JSONArray)value;throw new JSONException("Expected array: "+key); }
    public JSONArray optJSONArray(String key) { Object value=opt(key);return value instanceof JSONArray?(JSONArray)value:null; }
    public static String quote(String value) { return JSONSupport.stringify(value==null?"":value); }
    public static String numberToString(Number value) { return JSONSupport.numberToString(value); }
    public static Object wrap(Object value) { return JSONSupport.wrap(value); }
    @Override public String toString() { return JSONSupport.stringify(this); }
    public String toString(int indentFactor) { return toString(); }
}
