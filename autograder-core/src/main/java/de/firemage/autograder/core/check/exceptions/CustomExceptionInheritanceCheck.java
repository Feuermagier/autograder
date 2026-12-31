package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.declaration.CtClass;

import java.util.Map;

@ExecutableCheck(reportedProblems = {
    ProblemType.CUSTOM_EXCEPTION_INHERITS_RUNTIME_EXCEPTION,
    ProblemType.CUSTOM_EXCEPTION_INHERITS_ERROR
})
public class CustomExceptionInheritanceCheck extends IntegratedCheck {
    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtClass<?>>() {
            @Override
            public void process(CtClass<?> ctClass) {
                if (ctClass.isImplicit() || !ctClass.getPosition().isValidPosition()) {
                    return;
                }

                if (TypeUtil.isSubtypeOf(ctClass.getReference(), RuntimeException.class)) {
                    addLocalProblem(
                        ctClass,
                        new LocalizedMessage("custom-exception-inheritance-runtime", Map.of("name", ctClass.getSimpleName())),
                        ProblemType.CUSTOM_EXCEPTION_INHERITS_RUNTIME_EXCEPTION
                    );
                }

                if (TypeUtil.isSubtypeOf(ctClass.getReference(), Error.class)) {
                    addLocalProblem(
                        ctClass,
                        new LocalizedMessage("custom-exception-inheritance-error", Map.of("name", ctClass.getSimpleName())),
                        ProblemType.CUSTOM_EXCEPTION_INHERITS_ERROR
                    );
                }
            }
        });
    }
}
