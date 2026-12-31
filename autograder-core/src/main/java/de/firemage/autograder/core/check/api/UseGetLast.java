package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.visitor.filter.TypeFilter;

import java.util.List;
import java.util.Map;

@ExecutableCheck(reportedProblems = { ProblemType.USE_GET_LAST })
public class UseGetLast extends IntegratedCheck {
    // get throws an IndexOutOfBoundsException for an empty list, getLast a NoSuchElementException,
    // so a try statement that catches the former changes its behaviour
    private static boolean isCaughtAsIndexOutOfBounds(CtInvocation<?> ctInvocation) {
        CtElement child = ctInvocation;
        for (CtElement parent : ElementUtil.parents(ctInvocation)) {
            if (parent instanceof CtTry ctTry
                && child == ctTry.getBody()
                && ctTry.getCatchers()
                    .stream()
                    .map(CtCatch::getParameter)
                    .map(CtCatchVariable::getMultiTypes)
                    .flatMap(List::stream)
                    .anyMatch(caughtType -> TypeUtil.isSubtypeOf(caughtType, IndexOutOfBoundsException.class))) {
                return true;
            }

            child = parent;
        }
        return false;
    }

    private void checkGetLast(CtInvocation<?> ctInvocation) {
        CtExpression<?> receiver = ctInvocation.getTarget();
        // two calls might return different lists: getNames().get(getNames().size() - 1)
        if (!(receiver instanceof CtVariableRead<?>)
            || !receiver.getElements(new TypeFilter<>(CtAbstractInvocation.class)).isEmpty()) {
            return;
        }

        if (!MethodUtil.isSignatureEqualTo(ctInvocation.getExecutable(), null, "get", int.class)
            || !TypeUtil.isSubtypeOf(ExpressionUtil.getExpressionType(receiver), List.class)) {
            return;
        }

        // the index must be size() - 1
        if (!(ctInvocation.getArguments().getFirst() instanceof CtBinaryOperator<?> subtraction)
            || subtraction.getKind() != BinaryOperatorKind.MINUS
            || !ExpressionUtil.isIntegerLiteral(ExpressionUtil.resolveConstant(subtraction.getRightHandOperand()), 1)
            || !(subtraction.getLeftHandOperand() instanceof CtInvocation<?> sizeCall)
            || !MethodUtil.isSignatureEqualTo(sizeCall.getExecutable(), int.class, "size")) {
            return;
        }

        // the lists must be the same, for example names and names, but not names and other.names
        if (!receiver.equals(sizeCall.getTarget())) {
            return;
        }

        if (isCaughtAsIndexOutOfBounds(ctInvocation)) {
            return;
        }

        this.addLocalProblem(
            ctInvocation,
            new LocalizedMessage(
                "suggest-replacement",
                Map.of(
                    "original", ctInvocation.toString(),
                    "suggestion", "%s.getLast()".formatted(ExpressionUtil.toReceiverString(receiver))
                )
            ),
            ProblemType.USE_GET_LAST
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        // List#getLast was added in Java 21
        if (this.getRoot().getVersion().getVersionNumber() < 21) {
            return;
        }

        staticAnalysis.processWith(new AbstractProcessor<CtInvocation<?>>() {
            @Override
            public void process(CtInvocation<?> ctInvocation) {
                if (ctInvocation.isImplicit() || !ctInvocation.getPosition().isValidPosition()) {
                    return;
                }

                checkGetLast(ctInvocation);
            }
        });
    }
}
