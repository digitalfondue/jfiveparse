package ch.digitalfondue.jfiveparse;

import org.junit.jupiter.api.Assertions;

import java.util.List;
import java.util.Objects;

final class CssTestAssert {

    private CssTestAssert() {
    }

    static void assertEquals(Object expected, Object actual) {
        if (!selectorEquals(expected, actual)) {
            Assertions.fail("expected: " + describe(expected) + " but was: " + describe(actual));
        }
    }

    private static boolean selectorEquals(Object expected, Object actual) {
        if (expected == actual) {
            return true;
        }
        if (expected == null || actual == null) {
            return false;
        }
        if (expected instanceof List<?> expectedList && actual instanceof List<?> actualList) {
            if (expectedList.size() != actualList.size()) {
                return false;
            }
            for (int i = 0; i < expectedList.size(); i++) {
                if (!selectorEquals(expectedList.get(i), actualList.get(i))) {
                    return false;
                }
            }
            return true;
        }
        if (expected instanceof CSS.CssSelector e && actual instanceof CSS.CssSelector a) {
            return e.selectorType == a.selectorType &&
                    Objects.equals(e.name, a.name) &&
                    Objects.equals(e.namespace, a.namespace) &&
                    Objects.equals(e.value, a.value) &&
                    e.type == a.type &&
                    e.ignoreCase == a.ignoreCase &&
                    selectorEquals(e.subselectors, a.subselectors);

        }
        return false;
    }

    private static String describe(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof List<?> list) {
            var sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(describe(list.get(i)));
            }
            return sb.append(']').toString();
        }
        if (value instanceof CSS.CssSelector s) {
            return "CssSelector[selectorType=" + s.selectorType + ", name=" + s.name + ", namespace=" + s.namespace
                    + ", value=" + s.value + ", type=" + s.type + ", ignoreCase=" + s.ignoreCase
                    + ", subselectors=" + describe(s.subselectors) + "]";
        }
        return String.valueOf(value);
    }
}
