package com.uxplima.auth.paper.adapter.outbound.log;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.filter.AbstractFilter;

public final class PasswordLogFilter extends AbstractFilter {

    private final PasswordMask mask;

    public PasswordLogFilter(PasswordMask mask) {
        this.mask = Objects.requireNonNull(mask, "mask");
    }

    @Override
    public Result filter(LogEvent event) {
        String line = event.getMessage().getFormattedMessage();
        if (line == null) {
            return Result.NEUTRAL;
        }
        String masked = mask.mask(line);
        if (masked.equals(line)) {
            return Result.NEUTRAL;
        }
        LogManager.getLogger(event.getLoggerName()).log(event.getLevel(), masked);
        return Result.DENY;
    }
}
