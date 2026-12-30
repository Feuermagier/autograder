package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import de.firemage.autograder.core.integrated.UsesFinder;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtAssignment;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtBreak;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtForEach;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtOperatorAssignment;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtThrow;
import spoon.reflect.code.CtVariableAccess;
import spoon.reflect.code.CtVariableWrite;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.reflect.reference.CtTypeReference;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@ExecutableCheck(reportedProblems = {ProblemType.USE_CONTAINS})
public class UseContains extends IntegratedCheck {
    // the value compared with the element, if the condition is true exactly for the elements contains looks for
    private static CtExpression<?> findSearchedValue(CtExpression<Boolean> condition, CtVariableAccess<?> elementAccess) {
        List<CtExpression<?>> compared = switch (condition) {
            case CtInvocation<?> equals
                when MethodUtil.isSignatureEqualTo(equals.getExecutable(), boolean.class, "equals", Object.class) ->
                List.of(equals.getTarget(), equals.getArguments().getFirst());
            // for other types == might not give the same result as equals
            case CtBinaryOperator<?> operator
                when operator.getKind() == BinaryOperatorKind.EQ && elementAccess.getType().isEnum() ->
                List.of(operator.getLeftHandOperand(), operator.getRightHandOperand());
            default -> List.of();
        };

        int index = compared.indexOf(elementAccess);
        return index == -1 ? null : compared.get(1 - index);
    }

    // whether it makes no difference if the statements are executed for one or for several elements
    private static boolean isEnoughToRunOnce(List<CtStatement> statements) {
        if (statements.isEmpty()) {
            return false;
        }

        return switch (statements.getLast()) {
            case CtReturn<?> _, CtBreak _, CtThrow _ -> true;
            case CtOperatorAssignment<?, ?> _ -> false;
            case CtAssignment<?, ?> ctAssignment -> statements.size() == 1
                && ctAssignment.getAssigned() instanceof CtVariableWrite<?>
                && ExpressionUtil.tryGetBooleanLiteral(ctAssignment.getAssignment()).isPresent();
            default -> false;
        };
    }

    private void checkContains(CtForEach ctForEach) {
        CtTypeReference<?> type = ctForEach.getExpression().getType();
        String iterable = ctForEach.getExpression().toString();
        if (type instanceof CtArrayTypeReference<?> arrayType) {
            // Arrays.asList does not work for arrays of primitives
            if (arrayType.getComponentType().isPrimitive()) {
                return;
            }
            iterable = "Arrays.asList(%s)".formatted(iterable);
        } else if (!TypeUtil.isSubtypeOf(type, Collection.class)) {
            return;
        }

        List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctForEach.getBody());
        if (statements.size() != 1
            || !(statements.getFirst() instanceof CtIf ctIf)
            || ctIf.getElseStatement() != null
            || !isEnoughToRunOnce(StatementUtil.getEffectiveStatements(ctIf.getThenStatement()))) {
            return;
        }

        // contains only allows the element in the comparison
        List<CtVariableAccess<?>> elementAccesses = UsesFinder.variableUses(ctForEach.getVariable()).toList();
        if (elementAccesses.size() != 1) {
            return;
        }

        CtExpression<?> value = findSearchedValue(ctIf.getCondition(), elementAccesses.getFirst());
        // contains evaluates the value only once
        if (value == null || value.isImplicit() || !ExpressionUtil.isSideEffectFree(value)) {
            return;
        }

        this.addLocalProblem(
            ctForEach,
            new LocalizedMessage(
                "common-reimplementation",
                Map.of("suggestion", "%s.contains(%s)".formatted(iterable, value))
            ),
            ProblemType.USE_CONTAINS
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtForEach>() {
            @Override
            public void process(CtForEach ctForEach) {
                if (ctForEach.isImplicit() || !ctForEach.getPosition().isValidPosition()) {
                    return;
                }

                checkContains(ctForEach);
            }
        });
    }
}
