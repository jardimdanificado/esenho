package org.json;

import java.util.*;
import java.lang.reflect.Array;

/** Test-runtime JSONArray facade; see JSONObject. */
public class JSONArray implements Iterable<Object> {
    final ArrayList<Object> values=new ArrayList<>();
    public JSONArray() {}
    public JSONArray(String text) {
        Object parsed=JSONSupport.parse(text);
        if(!(parsed instanceof JSONArray))throw new JSONException("Expected JSON array");
        values.addAll(((JSONArray)parsed).values);
    }
    public JSONArray(Collection<?> source) { for(Object value:source)values.add(JSONSupport.wrap(value)); }
    public JSONArray(Object array) {
        if(array==null || !array.getClass().isArray())throw new JSONException("Expected array");
        for(int i=0;i<Array.getLength(array);i++)values.add(JSONSupport.wrap(Array.get(array,i)));
    }
    public int length() { return values.size(); }
    public JSONArray put(Object value) { values.add(JSONSupport.wrap(value));return this; }
    public JSONArray put(boolean value) { return put(Boolean.valueOf(value)); }
    public JSONArray put(int value) { return put(Integer.valueOf(value)); }
    public JSONArray put(long value) { return put(Long.valueOf(value)); }
    public JSONArray put(double value) { return put(Double.valueOf(value)); }
    public JSONArray put(int index,Object value) {
        if(index<0)throw new JSONException("Negative index");
        while(values.size()<=index)values.add(JSONObject.NULL);
        values.set(index,JSONSupport.wrap(value));return this;
    }
    public Object get(int index) { if(index<0 || index>=length())throw new JSONException("Missing index: "+index);return values.get(index); }
    public Object opt(int index) { return index<0 || index>=length()?null:values.get(index); }
    public Object remove(int index) { return index<0 || index>=length()?null:values.remove(index); }
    public boolean isNull(int index) { Object value=opt(index);return value==null || value==JSONObject.NULL; }
    public String getString(int index) { Object value=get(index);if(value instanceof String)return (String)value;throw new JSONException("Expected string at "+index); }
    public String optString(int index) { return optString(index,""); }
    public String optString(int index,String fallback) { Object value=opt(index);return value==null || value==JSONObject.NULL?fallback:String.valueOf(value); }
    public int getInt(int index) { return JSONSupport.number(get(index)).intValue(); }
    public int optInt(int index) { return optInt(index,0); }
    public int optInt(int index,int fallback) { try{return JSONSupport.number(get(index)).intValue();}catch(RuntimeException error){return fallback;} }
    public long getLong(int index) { return JSONSupport.number(get(index)).longValue(); }
    public long optLong(int index,long fallback) { try{return JSONSupport.number(get(index)).longValue();}catch(RuntimeException error){return fallback;} }
    public double getDouble(int index) { return JSONSupport.number(get(index)).doubleValue(); }
    public double optDouble(int index) { return optDouble(index,Double.NaN); }
    public double optDouble(int index,double fallback) { try{return JSONSupport.number(get(index)).doubleValue();}catch(RuntimeException error){return fallback;} }
    public boolean getBoolean(int index) { return JSONSupport.bool(get(index)); }
    public boolean optBoolean(int index,boolean fallback) { try{return JSONSupport.bool(get(index));}catch(RuntimeException error){return fallback;} }
    public JSONObject getJSONObject(int index) { Object value=get(index);if(value instanceof JSONObject)return (JSONObject)value;throw new JSONException("Expected object at "+index); }
    public JSONObject optJSONObject(int index) { Object value=opt(index);return value instanceof JSONObject?(JSONObject)value:null; }
    public JSONArray getJSONArray(int index) { Object value=get(index);if(value instanceof JSONArray)return (JSONArray)value;throw new JSONException("Expected array at "+index); }
    public JSONArray optJSONArray(int index) { Object value=opt(index);return value instanceof JSONArray?(JSONArray)value:null; }
    public String join(String separator) { StringJoiner out=new StringJoiner(separator);for(Object value:values)out.add(JSONSupport.stringify(value));return out.toString(); }
    @Override public Iterator<Object> iterator() { return values.iterator(); }
    @Override public String toString() { return JSONSupport.stringify(this); }
    public String toString(int indentFactor) { return toString(); }
}
