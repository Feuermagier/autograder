package de.firemage.autograder.core.check.oop;

import spoon.reflect.declaration.CtParameter;
import spoon.reflect.reference.CtTypeReference;

// CtParameter also compares modifiers and comments, so the name and the type are compared instead
record ParameterKey(String name, CtTypeReference<?> type) {
    static ParameterKey of(CtParameter<?> ctParameter) {
        return new ParameterKey(ctParameter.getSimpleName(), ctParameter.getType());
    }
}
