package com.soumyajitxd.stillwatchingcore;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JavaWorkerVersionTest {
    @Test
    void testWorkerUsesJava17() {
        System.out.println("Test worker Java version: " + System.getProperty("java.version"));
        System.out.println("Test worker Java home: " + System.getProperty("java.home"));
        System.out.println("Test worker executable: " + ProcessHandle.current().info().command().orElse("unavailable"));
        assertEquals(17, Runtime.version().feature());
    }
}
