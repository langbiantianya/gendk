package com.sensorsdata.analytics.sso.utils;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.Map;
import lombok.experimental.UtilityClass;

@UtilityClass
public final class JsonUtil {
    private static final ObjectMapper _mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final String DOT = "\\.";

    public static String toJsonSting(Object object) throws JacksonException {
        return _mapper.writeValueAsString(object);
    }

    public static <T> T fromBean(String s, Class<T> var2) throws IOException {
        return (T)_mapper.readValue(s, var2);
    }

    public static <T> T fromBean(Object o, Class<T> var2) {
        return (T)_mapper.convertValue(o, var2);
    }

    public static JsonNode toJsonNode(String s) throws IOException {
        return _mapper.readTree(s);
    }

    public static JsonNode toJsonNode(Object o) {
        return _mapper.valueToTree(o);
    }

    public static ObjectNode getObjectNode() {
        return _mapper.createObjectNode();
    }

    public static JsonNode getJsonValue(String key, JsonNode o) {
        JsonNode tmp = o;
        for (String field : key.split(DOT)) {
            if (!tmp.has(field)) {
                return null;
            }
            tmp = tmp.get(field);
        }
        return tmp;
    }

    public static Object getMapValue(String key, Object o) {
        Object tmp = o;
        StringBuilder tmpKey = new StringBuilder();
        for (String field : key.split(DOT)) {
            if (tmp instanceof Map) {
                tmpKey.append(field);
                Map map = (Map)tmp;
                if (map.containsKey(tmpKey.toString())) {
                    tmp = map.get(tmpKey.toString());
                    tmpKey.setLength(0);
                    continue;
                }
                tmpKey.append(".");
                continue;
            }
            return null;
        }
        if (tmpKey.length() == 0) {
            return tmp;
        }
        return null;
    }
}
