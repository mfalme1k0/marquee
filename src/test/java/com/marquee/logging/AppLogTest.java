package com.marquee.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AppLogTest {

    private final RecordingLogger first = new RecordingLogger();
    private final RecordingLogger second = new RecordingLogger();

    @BeforeEach
    @AfterEach
    void clearHolder() {
        AppLog.resetForTests();
    }

    @Test
    void installThenGetReturnsSameInstance() {
        AppLog.install(first);
        assertSame(first, AppLog.get());
    }

    @Test
    void installTwiceFails() {
        AppLog.install(first);
        assertThrows(IllegalStateException.class, () -> AppLog.install(second));
        assertSame(first, AppLog.get());
    }

    @Test
    void upgradeReplacesTheLogger() {
        AppLog.install(first);
        AppLog.upgrade(second);
        assertSame(second, AppLog.get());
    }

    @Test
    void upgradeWithoutInstallFails() {
        assertThrows(IllegalStateException.class, () -> AppLog.upgrade(first));
    }

    @Test
    void getBeforeInstallFails() {
        assertThrows(IllegalStateException.class, AppLog::get);
    }

    @Test
    void installRejectsNull() {
        assertThrows(NullPointerException.class, () -> AppLog.install(null));
    }

    @Test
    void upgradeRejectsNull() {
        AppLog.install(first);
        assertThrows(NullPointerException.class, () -> AppLog.upgrade(null));
        assertSame(first, AppLog.get());
    }

    @Test
    void resetAllowsAFreshInstall() {
        AppLog.install(first);
        AppLog.resetForTests();
        AppLog.install(second);
        assertSame(second, AppLog.get());
        second.info("probe", Map.of());
        assertEquals(1, second.events().size());
    }
}
