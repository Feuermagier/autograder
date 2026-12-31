package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtRecord;
import spoon.reflect.declaration.CtType;

@ExecutableCheck(reportedProblems = { ProblemType.EQUALS_HASHCODE_COMPARABLE_CONTRACT })
public class EqualsHashCodeComparableContract extends IntegratedCheck {
    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtType<?>>() {
            @Override
            public void process(CtType<?> ctType) {
                if (!ctType.isClass() && !ctType.isEnum() && !(ctType instanceof CtRecord)) {
                    return;
                }

                boolean hasEquals = false;
                boolean hasHashCode = false;

                for (CtMethod<?> ctMethod : ctType.getMethods()) {
                    // equals(Point other) does not override equals(Object)
                    if (MethodUtil.isSignatureEqualTo(ctMethod.getReference(), boolean.class, "equals", Object.class)) {
                        hasEquals = true;
                    } else if (MethodUtil.isSignatureEqualTo(ctMethod.getReference(), int.class, "hashCode")) {
                        hasHashCode = true;
                    }
                }

                boolean implementsComparable =
                    ctType.getSuperInterfaces()
                          .stream()
                          .anyMatch(ctTypeReference -> TypeUtil.isTypeEqualTo(ctTypeReference, Comparable.class));

                if (!hasEquals && hasHashCode
                    || hasEquals && !hasHashCode
                    || implementsComparable && !(hasEquals && hasHashCode)) {
                    addLocalProblem(
                        ctType,
                        new LocalizedMessage("equals-hashcode-comparable-contract"),
                        ProblemType.EQUALS_HASHCODE_COMPARABLE_CONTRACT
                    );
                }
            }
        });
    }
}
