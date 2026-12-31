package de.firemage.autograder.core.check.general;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtExpression;
import spoon.reflect.factory.Factory;

import java.util.Map;

@ExecutableCheck(reportedProblems = { ProblemType.STRING_COMPARE_BY_REFERENCE })
public class StringCompareCheck extends IntegratedCheck {
    private static boolean isStringComparison(CtExpression<?> lhs, CtExpression<?> rhs) {
        return !ExpressionUtil.isNullLiteral(lhs)
            && !ExpressionUtil.isNullLiteral(rhs)
            && (TypeUtil.isString(ExpressionUtil.getExpressionType(lhs)) || TypeUtil.isString(ExpressionUtil.getExpressionType(rhs)));
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtBinaryOperator<?>>() {
            @Override
            public void process(CtBinaryOperator<?> operator) {
                if (operator.getKind() != BinaryOperatorKind.EQ && operator.getKind() != BinaryOperatorKind.NE) {
                    return;
                }

                CtExpression<?> lhs = operator.getLeftHandOperand();
                CtExpression<?> rhs = operator.getRightHandOperand();

                if (isStringComparison(lhs, rhs)) {
                    Factory factory = operator.getFactory();
                    CtExpression<?> equalsCall = factory.createInvocation(
                        lhs.clone(),
                        factory.Type().get(java.lang.String.class).getMethod("equals", factory.Type().objectType()).getReference().clone(),
                        rhs.clone()
                    );
                    if (operator.getKind() == BinaryOperatorKind.NE) {
                        equalsCall = ExpressionUtil.negate(equalsCall);
                    }

                    addLocalProblem(operator, new LocalizedMessage(
                            "suggest-replacement",
                            Map.of(
                                "original", operator.toString(),
                                "suggestion", equalsCall.toString()
                            )
                        ),
                        ProblemType.STRING_COMPARE_BY_REFERENCE
                    );
                }
            }
        });
    }
}
