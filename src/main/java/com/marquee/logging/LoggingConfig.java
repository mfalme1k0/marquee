package com.marquee.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LoggingConfig {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingConfig.class);

    private LoggingConfig() {}


    public static void init() {

        LOG.info("Logging initialised");
    }
}