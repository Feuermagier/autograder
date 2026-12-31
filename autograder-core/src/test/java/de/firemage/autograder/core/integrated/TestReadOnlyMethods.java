package de.firemage.autograder.core.integrated;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TestReadOnlyMethods {
    @Test
    void testListedMethodsExist() {
        ExpressionUtil.READ_ONLY_METHODS.forEach((type, methods) -> {
            for (String name : methods) {
                assertTrue(
                    Arrays.stream(type.getMethods()).anyMatch(method -> method.getName().equals(name)),
                    "%s has no method %s".formatted(type.getName(), name)
                );
            }
        });
    }
}
