package de.firemage.autograder.core.integrated;

import org.junit.jupiter.api.Test;
import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.reference.CtTypeReference;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestTypeUtil {
    private static CtTypeReference<?> fieldType(String name) {
        CtClass<?> ctClass = Launcher.parseClass("""
            class Test<T, S extends String> {
                java.util.HashMap<String, String> map;
                T value;
                S text;
            }
            """);

        return ctClass.getField(name).getType();
    }

    @Test
    void testTypeArgumentsAreIgnoredForClasses() {
        CtTypeReference<?> map = fieldType("map");

        assertTrue(TypeUtil.isTypeEqualTo(map, HashMap.class));
        assertFalse(TypeUtil.isTypeEqualTo(map, map.getFactory().createCtTypeReference(HashMap.class)));
    }

    @Test
    void testTypeVariableIsNotItsBound() {
        assertFalse(TypeUtil.isTypeEqualTo(fieldType("value"), Object.class));
        assertFalse(TypeUtil.isTypeEqualTo(fieldType("text"), String.class));
    }
}
