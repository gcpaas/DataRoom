package com.gccloud.gcpaas.dataroom.core.mcp;

import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentDefinition;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** MCP 写入不经过设计器，按 biz-component/definition.ts 的 configSchema 检查结构，不执行源码。 */
final class BizComponentDraftValidator {
    private static final Pattern KEY = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*");
    private static final Set<String> RESERVED = Set.of("prototype", "__proto__", "constructor", "toString",
            "toLocaleString", "valueOf", "isPrototypeOf", "propertyIsEnumerable", "hasOwnProperty",
            "__defineGetter__", "__defineSetter__", "__lookupGetter__", "__lookupSetter__");

    private BizComponentDraftValidator() {}

    static void validate(BizComponentDefinition draft) {
        if (draft == null || !text(draft.source()) || draft.config() == null) {
            throw new DataRoomException("请提供完整的业务组件源码和配置");
        }
        Map<String, Object> config = draft.config();
        Set<String> keys = new HashSet<>();
        for (Object value : array(config, "properties")) {
            if (!(value instanceof Map<?, ?> p) || !key(p.get("key")) || !keys.add((String) p.get("key"))
                    || !text(p.get("label")) || !validProperty(p)) {
                throw new DataRoomException("业务组件样式属性无效或标识重复");
            }
        }
        Set<String> fields = new HashSet<>();
        for (Object value : array(config, "fields")) {
            if (!(value instanceof Map<?, ?> f) || !key(f.get("name")) || !fields.add((String) f.get("name"))
                    || !text(f.get("desc")) || !(f.get("required") instanceof Boolean) || !(f.get("multiple") instanceof Boolean)) {
                throw new DataRoomException("业务组件数据字段无效或标识重复");
            }
        }
        Set<String> methods = new HashSet<>();
        for (Object value : array(config, "events")) {
            if (!(value instanceof Map<?, ?> e) || !key(e.get("method")) || !methods.add((String) e.get("method"))
                    || !text(e.get("name")) || !(e.get("desc") instanceof String)) {
                throw new DataRoomException("业务组件交互事件无效或标识重复");
            }
            for (Object param : array(e, "paramsList")) {
                if (!(param instanceof Map<?, ?> p) || !key(p.get("name")) || !text(p.get("desc")) || !text(p.get("type"))) {
                    throw new DataRoomException("业务组件事件参数无效");
                }
            }
        }
        if (array(config, "mock").stream().anyMatch(row -> !(row instanceof Map))) {
            throw new DataRoomException("业务组件示例数据必须为对象数组");
        }
    }

    private static boolean validProperty(Map<?, ?> p) {
        if (!(p.get("type") instanceof String type)
                || p.containsKey("group") && !text(p.get("group"))
                || p.containsKey("unit") && !(p.get("unit") instanceof String)
                || p.containsKey("pairColor") && !key(p.get("pairColor"))) return false;
        List<?> options = p.containsKey("options") ? array(p, "options") : List.of();
        Set<String> optionValues = new HashSet<>();
        for (Object option : options) {
            // 兼容原有字符串选项；新配置的 label 只用于展示。
            Object optionValue = option;
            if (option instanceof Map<?, ?> item) {
                if (!text(item.get("label"))) return false;
                optionValue = item.get("value");
            }
            if (!text(optionValue) || !optionValues.add((String) optionValue)) return false;
        }
        Object value = p.get("value");
        return switch (type) {
            case "text", "color" -> value instanceof String;
            case "number" -> value instanceof Number n && Double.isFinite(n.doubleValue());
            case "switch" -> value instanceof Boolean;
            case "select" -> value instanceof String && optionValues.contains(value);
            default -> false;
        };
    }

    private static List<?> array(Map<?, ?> config, String name) {
        if (config.get(name) instanceof List<?> list) return list;
        throw new DataRoomException("业务组件配置缺少数组：" + name);
    }

    private static boolean key(Object value) {
        return value instanceof String s && KEY.matcher(s).matches() && !RESERVED.contains(s);
    }

    private static boolean text(Object value) {
        return value instanceof String s && !s.isBlank();
    }
}
