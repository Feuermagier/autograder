package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtTypedElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtTypeReference;

import java.util.Optional;

@ExecutableCheck(reportedProblems = { ProblemType.OPTIONAL_TRI_STATE })
public class OptionalBadPractices extends IntegratedCheck {
    private void checkCtVariable(CtTypedElement<?> ctTypedElement) {
        CtTypeReference<?> ctTypeReference = ctTypedElement.getType();
        if (ctTypeReference == null || ctTypeReference.isImplicit() || !ctTypeReference.getPosition().isValidPosition()) {
            return;
        }

        if (!TypeUtil.isTypeEqualTo(ctTypeReference, Optional.class)) {
            return;
        }

        // Check if the Optional is used as a tri-state:
        boolean isTriState =
            ctTypeReference.getActualTypeArguments().stream()
                           .anyMatch(typeArgument -> TypeUtil.isTypeEqualTo(typeArgument, Boolean.class));

        if (isTriState) {
            this.addLocalProblem(
                ctTypeReference,
                new LocalizedMessage("optional-tri-state"),
                ProblemType.OPTIONAL_TRI_STATE
            );
        }
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtTypedElement<?>>() {
            @Override
            public void process(CtTypedElement<?> ctTypedElement) {
                if (ctTypedElement.isImplicit() || !ctTypedElement.getPosition().isValidPosition()) {
                    return;
                }

                if (ctTypedElement instanceof CtVariable<?> || ctTypedElement instanceof CtMethod<?>) {
                    checkCtVariable(ctTypedElement);
                }
            }
        });
    }
}
