package com.sensorsdata.analytics.sso.utils;

import ch.qos.logback.core.spi.ContextAwareBase;
import ch.qos.logback.core.spi.PropertyDefiner;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
public class LogPropertyDefiner extends ContextAwareBase implements PropertyDefiner {
    private static final String S_COMMA = ",";
    private static final String CUSTOM_LOGGER_ARG = "custom.logger";

    private String argument;
    private Integer index;

    @Override
    public String getPropertyValue() {
        String value = System.getProperty(argument);
        if (isBlank(value)) {
            return null;
        }
        String[] args = value.split(S_COMMA);
        if (args.length <= index) {
            return null;
        }
        return args[index];
    }

    public boolean isBlank(CharSequence cs) {
        int strLen;
        if (cs == null || (strLen = cs.length()) == 0) {
            return true;
        }
        for (int i = 0; i < strLen; ++i) {
            if (!Character.isWhitespace(cs.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
