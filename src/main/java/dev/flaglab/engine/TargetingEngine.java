package dev.flaglab.engine;

import dev.flaglab.domain.RuleOperator;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class TargetingEngine {

    public boolean matches(List<RuleSnapshot> rules, Map<String, Object> attributes) {
        if (rules == null || rules.isEmpty()) {
            return true;
        }
        Map<String, Object> attrs = attributes == null ? Map.of() : attributes;
        for (RuleSnapshot rule : rules) {
            if (!matchesRule(rule, attrs)) {
                return false;
            }
        }
        return true;
    }

    boolean matchesRule(RuleSnapshot rule, Map<String, Object> attributes) {
        Object raw = lookup(attributes, rule.attribute());
        String actual = raw == null ? null : stringify(raw);
        List<String> expected = rule.values() == null ? List.of() : rule.values();

        return switch (rule.operator()) {
            case EXISTS -> actual != null;
            case NOT_EXISTS -> actual == null;
            case EQ -> actual != null && !expected.isEmpty() && equalsIgnoreCase(actual, expected.get(0));
            case NEQ -> actual == null || expected.isEmpty() || !equalsIgnoreCase(actual, expected.get(0));
            case IN -> actual != null && expected.stream().anyMatch(v -> equalsIgnoreCase(actual, v));
            case NOT_IN -> actual == null || expected.stream().noneMatch(v -> equalsIgnoreCase(actual, v));
        };
    }

    private static Object lookup(Map<String, Object> attributes, String attribute) {
        if (attributes.containsKey(attribute)) {
            return attributes.get(attribute);
        }
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(attribute)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String stringify(Object value) {
        if (value instanceof Boolean bool) {
            return bool.toString();
        }
        return String.valueOf(value);
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        return left.toLowerCase(Locale.ROOT).equals(right.toLowerCase(Locale.ROOT));
    }

    public record RuleSnapshot(String attribute, RuleOperator operator, List<String> values) {
    }
}
