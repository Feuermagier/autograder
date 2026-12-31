package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.TypeUtil;
import java.util.List;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtTryWithResource;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.filter.CompositeFilter;
import spoon.reflect.visitor.filter.FilteringOperator;
import spoon.reflect.visitor.filter.TypeFilter;

@ExecutableCheck(reportedProblems = { ProblemType.NUMBER_FORMAT_EXCEPTION_IGNORED })
public class NumberFormatExceptionIgnored extends IntegratedCheck {
    @SuppressWarnings("unchecked")
    private static boolean isNumberFormatExceptionCaught(CtInvocation<?> ctInvocation) {
        CtTypeReference<?> numberFormatException = ctInvocation.getFactory().createCtTypeReference(NumberFormatException.class);
        return ctInvocation.getParent(new CompositeFilter<>(
            FilteringOperator.INTERSECTION,
            new TypeFilter<>(CtTry.class),
            ctTry -> ctTry.getCatchers()
                .stream()
                .map(CtCatch::getParameter)
                .map(CtCatchVariable::getMultiTypes)
                .flatMap(List::stream)
                .anyMatch(numberFormatException::isSubtypeOf)
                // the catch and finally blocks are not covered by their own try, the resources are
                && (ElementUtil.isNestedOrSame(ctInvocation, ctTry.getBody())
                    || ctTry instanceof CtTryWithResource ctTryWithResource
                        && ctTryWithResource.getResources().stream().anyMatch(ctResource -> ElementUtil.isNestedOrSame(ctInvocation, ctResource)))
        )) != null;
    }
    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        boolean hasCaughtAnyException = staticAnalysis.getModel().filterChildren(CtCatch.class::isInstance).first() != null;
        // if exception handling is not present, we don't need to check for ignored exceptions
        if (!hasCaughtAnyException) {
            return;
        }

        staticAnalysis.processWith(new AbstractProcessor<CtInvocation<?>>() {
            @Override
            public void process(CtInvocation<?> ctInvocation) {
                if (ctInvocation.isImplicit() || !ctInvocation.getPosition().isValidPosition()) {
                    return;
                }

                if (MethodUtil.isSignatureEqualTo(ctInvocation.getExecutable(), int.class, "parseInt", String.class)
                    && TypeUtil.isTypeEqualTo(ctInvocation.getExecutable().getDeclaringType(), Integer.class)
                    && !isNumberFormatExceptionCaught(ctInvocation)) {
                    addLocalProblem(
                        ctInvocation,
                        new LocalizedMessage("number-format-exception-ignored"),
                        ProblemType.NUMBER_FORMAT_EXCEPTION_IGNORED
                    );
                }
            }
        });
    }
}
