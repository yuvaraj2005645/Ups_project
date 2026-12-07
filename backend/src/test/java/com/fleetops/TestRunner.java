package com.fleetops;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockitoAnnotations;

import java.lang.reflect.Method;
import java.util.List;

public class TestRunner {

    private static final List<Class<?>> TEST_CLASSES = List.of(
            com.fleetops.security.JwtUtilTest.class,
            com.fleetops.service.AuthServiceTest.class,
            com.fleetops.service.EmailServiceTest.class,
            com.fleetops.service.EmailTemplateServiceTest.class,
            com.fleetops.service.VehicleServiceTest.class,
            com.fleetops.service.RouteServiceTest.class,
            com.fleetops.service.DeliveryServiceTest.class
    );

    public static void main(String[] args) {
        System.out.println("=================================================");
        System.out.println("   FleetOps Test Suite - Running Focused Tests   ");
        System.out.println("=================================================");

        int total = 0;
        int passed = 0;
        int failed = 0;

        for (Class<?> testClass : TEST_CLASSES) {
            System.out.println("\n[SUITE] " + testClass.getSimpleName());

            Method[] methods = testClass.getDeclaredMethods();
            for (Method method : methods) {
                if (method.isAnnotationPresent(Test.class)) {
                    total++;
                    String testName = method.getName();
                    DisplayName displayName = method.getAnnotation(DisplayName.class);
                    if (displayName != null) {
                        testName = displayName.value();
                    }

                    try {
                        Object instance = testClass.getDeclaredConstructor().newInstance();
                        AutoCloseable mocks = MockitoAnnotations.openMocks(instance);

                        // Run @BeforeEach
                        for (Method m : testClass.getDeclaredMethods()) {
                            if (m.isAnnotationPresent(BeforeEach.class)) {
                                m.setAccessible(true);
                                m.invoke(instance);
                            }
                        }

                        // Run @Test
                        method.setAccessible(true);
                        method.invoke(instance);

                        if (mocks != null) {
                            mocks.close();
                        }

                        System.out.println("  PASSED: " + testName);
                        passed++;
                    } catch (Throwable t) {
                        System.err.println("  FAILED: " + testName);
                        Throwable cause = t.getCause() != null ? t.getCause() : t;
                        cause.printStackTrace(System.err);
                        failed++;
                    }
                }
            }
        }

        System.out.println("\n=================================================");
        System.out.println(String.format("Results: Total: %d, Passed: %d, Failed: %d", total, passed, failed));
        System.out.println("=================================================");

        if (failed > 0) {
            System.exit(1);
        }
    }
}
