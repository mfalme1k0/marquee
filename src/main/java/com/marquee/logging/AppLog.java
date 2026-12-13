package com.marquee.logging;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

//process wide access to the application logger
public final class AppLog {

    private static final AtomicReference<AppLogger> HOLDER = new AtomicReference<>();

    private AppLog() {}

    //install either bootstrap or full logger
    public static void install(AppLogger logger) {
        Objects.requireNonNull(logger, "logger");
        if (!HOLDER.compareAndSet(null, logger)) {
            throw new IllegalStateException("AppLog already installed");
        }
    }

    //replace bootstrap logger with db logging
    public static void upgrade(AppLogger fullLogger) {
        Objects.requireNonNull(fullLogger, "fullLogger");
        AppLogger previous = HOLDER.getAndSet(fullLogger);
        if (previous == null) {
            throw new IllegalStateException("AppLog was never installed");
        }
    }


    public static AppLogger get() {
        AppLogger logger = HOLDER.get();
        if (logger == null) {
            throw new IllegalStateException("AppLog not installed yet");
        }
        return logger;
    }

   //clears holder for tests that execute from the project root more than once
    public static void resetForTests() {
        HOLDER.set(null);
    }
}
