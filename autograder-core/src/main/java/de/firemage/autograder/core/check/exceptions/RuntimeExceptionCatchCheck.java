package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtResource;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtThrow;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtTryWithResource;
import spoon.reflect.declaration.CtTypedElement;
import spoon.reflect.reference.CtTypeReference;

import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@ExecutableCheck(reportedProblems = {ProblemType.RUNTIME_EXCEPTION_CAUGHT})
public class RuntimeExceptionCatchCheck extends IntegratedCheck {
    private static final List<Class<?>> ALLOWED_EXCEPTIONS = List.of(NumberFormatException.class, DateTimeParseException.class);
    private static final List<Class<?>> TOO_BROAD_EXCEPTIONS = List.of(Exception.class, Throwable.class);

    // close is called implicitly at the end of the try, so there is no invocation to look at
    private static List<? extends CtTypeReference<?>> getTypesThrownByClose(CtTypeReference<?> resourceType) {
        return resourceType.getTypeErasure().getTypeDeclaration().getAllMethods()
            .stream()
            .filter(method -> MethodUtil.isSignatureEqualTo(method.getReference(), void.class, "close"))
            .flatMap(method -> method.getThrownTypes().stream())
            .toList();
    }

    // whether something in the try declares exactly this type, so that the student has no choice but to catch it
    private static boolean isRequiredToCatch(CtTry ctTry, CtTypeReference<?> caughtType) {
        Collection<CtTypeReference<?>> thrownTypes = new ArrayList<>(ElementUtil.getThrownTypes(ctTry.getBody()));
        if (ctTry instanceof CtTryWithResource tryWithResource) {
            for (CtResource<?> resource : tryWithResource.getResources()) {
                thrownTypes.addAll(ElementUtil.getThrownTypes(resource));
                thrownTypes.addAll(getTypesThrownByClose(((CtTypedElement<?>) resource).getType()));
            }
        }

        return thrownTypes.stream().anyMatch(thrownType -> TypeUtil.isTypeEqualTo(thrownType, caughtType));
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtCatch>() {
            @Override
            public void process(CtCatch ctCatch) {
                if (ctCatch.isImplicit() || !ctCatch.getPosition().isValidPosition()) {
                    return;
                }

                List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctCatch.getBody());
                // catching an exception to throw another is okay
                if (statements.size() == 1 && statements.get(0) instanceof CtThrow) {
                    return;
                }

                CtTry ctTry = (CtTry) ctCatch.getParent();
                for (CtTypeReference<?> type : ctCatch.getParameter().getMultiTypes()) {
                    // a thrown and immediately caught exception is reported by ExceptionControlFlowCheck
                    if (ExceptionControlFlowCheck.isThrownInTryBlock(ctTry, type)) {
                        continue;
                    }

                    LocalizedMessage message;
                    if (TypeUtil.isTypeEqualTo(type, TOO_BROAD_EXCEPTIONS)) {
                        if (isRequiredToCatch(ctTry, type)) {
                            continue;
                        }

                        message = new LocalizedMessage("exception-supertype-caught", Map.of("exception", type.getSimpleName()));
                    } else if (TypeUtil.isSubtypeOf(type, RuntimeException.class)
                        && !TypeUtil.isTypeEqualTo(type, ALLOWED_EXCEPTIONS)
                        && !ExceptionControlFlowCheck.shouldNeverBeCaught(type)) {
                        message = new LocalizedMessage("runtime-exception-caught", Map.of("exception", type.getSimpleName()));
                    } else {
                        continue;
                    }

                    addLocalProblem(
                        ExceptionControlFlowCheck.catchLocation(ctCatch, type),
                        message,
                        ProblemType.RUNTIME_EXCEPTION_CAUGHT
                    );
                }
            }
        });
    }
}
