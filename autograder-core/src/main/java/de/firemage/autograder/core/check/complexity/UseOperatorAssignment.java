package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.FactoryUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtAssignment;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtOperatorAssignment;
import spoon.reflect.reference.CtTypeReference;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ExecutableCheck(reportedProblems = {ProblemType.USE_OPERATOR_ASSIGNMENT})
public class UseOperatorAssignment extends IntegratedCheck {
    private static final List<Class<?>> NON_COMMUTATIVE_TYPES = List.of(String.class);
    private static final Set<BinaryOperatorKind> NON_ASSIGNABLE_OPERATORS = Set.of(
        BinaryOperatorKind.AND,
        BinaryOperatorKind.EQ,
        BinaryOperatorKind.GE,
        BinaryOperatorKind.GT,
        BinaryOperatorKind.INSTANCEOF,
        BinaryOperatorKind.LE,
        BinaryOperatorKind.LT,
        BinaryOperatorKind.NE,
        BinaryOperatorKind.OR
    );

    // the cast counts, `(String) value` is a string even if `value` is an `Object`
    private static boolean isCommutativeType(CtExpression<?> ctExpression) {
        return isCommutativeType(ExpressionUtil.getExpressionType(ctExpression));
    }

    private static boolean isCommutativeType(CtTypeReference<?> type) {
        return type == null
               || NON_COMMUTATIVE_TYPES.stream()
                                       .noneMatch(ty -> TypeUtil.isTypeEqualTo(type, ty));
    }

    // the type of the operation decides the order, not the type of the left side: `o = "a" + o` with `Object o`
    // is a string concatenation. `getType()` ignores casts, `(Object) ("a" + o)` is still a concatenation.
    private static boolean isCommutativeOperation(CtBinaryOperator<?> ctBinaryOperator) {
        return isCommutativeType(ctBinaryOperator.getType());
    }

    private static boolean isCommutative(BinaryOperatorKind binaryOperatorKind) {
        return List.of(
            BinaryOperatorKind.AND,
            BinaryOperatorKind.OR,
            BinaryOperatorKind.BITXOR,
            BinaryOperatorKind.BITAND,
            BinaryOperatorKind.BITOR,
            BinaryOperatorKind.MUL,
            BinaryOperatorKind.PLUS
        ).contains(binaryOperatorKind);
    }

    private static boolean isAssignable(BinaryOperatorKind binaryOperatorKind) {
        return !NON_ASSIGNABLE_OPERATORS.contains(binaryOperatorKind) && (isCommutative(binaryOperatorKind) || List.of(
            BinaryOperatorKind.MOD,
            BinaryOperatorKind.MINUS,
            BinaryOperatorKind.DIV,
            BinaryOperatorKind.SL,
            BinaryOperatorKind.SR,
            BinaryOperatorKind.USR
        ).contains(binaryOperatorKind));
    }

    // an operand with the operator in front of it, for example `- b` in `a - b`
    private record Operand(BinaryOperatorKind operator, CtExpression<?> expression) {
        // `a - b + c` is `a -= b - c` and `a / b / c` is `a /= b * c`
        private Operand invert() {
            BinaryOperatorKind inverted = switch (this.operator) {
                case PLUS -> BinaryOperatorKind.MINUS;
                case MINUS -> BinaryOperatorKind.PLUS;
                case DIV -> BinaryOperatorKind.MUL;
                default -> this.operator;
            };
            return new Operand(inverted, this.expression);
        }
    }

    private static boolean isSum(CtBinaryOperator<?> ctBinaryOperator) {
        return (ctBinaryOperator.getKind() == BinaryOperatorKind.PLUS || ctBinaryOperator.getKind() == BinaryOperatorKind.MINUS)
               && isCommutativeOperation(ctBinaryOperator);
    }

    // `+` and `-` of numbers form one chain, `%` and shifts are never chains
    private static boolean isSameChain(CtBinaryOperator<?> parent, CtBinaryOperator<?> child) {
        if (!child.getTypeCasts().isEmpty()) {
            return false;
        }

        if (isSum(parent)) {
            return isSum(child);
        }

        BinaryOperatorKind kind = parent.getKind();
        return child.getKind() == kind && (isCommutative(kind) || kind == BinaryOperatorKind.DIV);
    }

    /**
     * Splits a {@link CtBinaryOperator} into the operands of its chain. This is useful for expressions like
     * `a + b - c + d` which would be split into `a`, `+ b`, `- c`, and `+ d`.
     *
     * @param ctBinaryOperator the binary operator to split
     * @return a list of operands, the first one counts as added
     */
    private static List<Operand> splitCtBinaryOperator(CtBinaryOperator<?> ctBinaryOperator) {
        List<Operand> result = new ArrayList<>();

        var leftHandOperand = ctBinaryOperator.getLeftHandOperand();
        if (leftHandOperand instanceof CtBinaryOperator<?> leftBinaryOperator && isSameChain(ctBinaryOperator, leftBinaryOperator)) {
            result.addAll(splitCtBinaryOperator(leftBinaryOperator));
        } else {
            result.add(new Operand(BinaryOperatorKind.PLUS, leftHandOperand));
        }

        result.add(new Operand(ctBinaryOperator.getKind(), ctBinaryOperator.getRightHandOperand()));
        return result;
    }

    private static CtExpression<?> joinCtBinaryOperator(List<Operand> operands) {
        CtExpression<?> result = operands.getFirst().expression();
        for (Operand operand : operands.subList(1, operands.size())) {
            result = FactoryUtil.createBinaryOperator(result, operand.expression(), operand.operator());
        }

        return result;
    }

    // The first two operands must be integral and not of the type of the left side, for example
    // `long l = l * a * b` with `int a` and `int b` needs the cast `l *= (long) a * b`.
    private static boolean needsCastOfFirstOperand(BinaryOperatorKind operator, CtTypeReference<?> lhsType, List<Operand> rightSide) {
        if (rightSide.size() < 2
            || !List.of(BinaryOperatorKind.PLUS, BinaryOperatorKind.MINUS, BinaryOperatorKind.MUL, BinaryOperatorKind.DIV).contains(operator)
            || !TypeUtil.isTypeEqualTo(lhsType, long.class, float.class, double.class)) {
            return false;
        }

        return rightSide.stream().limit(2).allMatch(part -> {
            CtTypeReference<?> type = ExpressionUtil.getExpressionType(part.expression()).unbox();
            return TypeUtil.isTypeEqualTo(type, byte.class, short.class, char.class, int.class, long.class)
                   && !TypeUtil.isTypeEqualTo(type, lhsType);
        });
    }

    private static CtExpression<?> foldCtAssignment(CtAssignment<?, ?> ctAssignment) {
        // skip operator assignments:
        if (ctAssignment instanceof CtOperatorAssignment<?, ?>) {
            return ctAssignment;
        }

        // Both sides of the assignment must be present (obviously), and the rhs should be a binary operator
        CtExpression<?> lhs = ctAssignment.getAssigned();
        CtExpression<?> rhs = ctAssignment.getAssignment();
        if (lhs == null || !(rhs instanceof CtBinaryOperator<?> ctBinaryOperator)) {
            return ctAssignment;
        }

        // An operator assignment casts to the type of the left side, so only a cast to exactly that type can be left out.
        // `a += 1` is `a = (int) (a + 1)`, which is not the same as `a = (short) (a + 1)`.
        if (ctBinaryOperator.getTypeCasts().stream().anyMatch(typeCast -> !typeCast.equals(ExpressionUtil.getExpressionType(lhs)))) {
            return ctAssignment;
        }

        // We can only simplify assignments where the operator is assignable,
        // for example `a = a == b` can not be written as `a === b`
        BinaryOperatorKind operator = ctBinaryOperator.getKind();
        if (!isAssignable(operator)) {
            return ctAssignment;
        }

        // To support for example `a = b + c + a + d`, we split it by the operator
        List<Operand> parts = splitCtBinaryOperator(ctBinaryOperator);

        List<Operand> rightSide = new ArrayList<>();
        // This finds the first index where the lhs occurs in the parts (if it does)
        int matchingIndex = -1;
        for (int i = 0; i < parts.size(); i++) {
            var part = parts.get(i);
            // Directly using equals does not work, because things that are supposed to be equal,
            // are not. The .toString() comparison is a temporary solution, until the structural
            // equality code becomes usable for this use-case.
            // A subtracted lhs does not count, `a = b - a` can not be written with `-=`.
            if (matchingIndex == -1 && part.operator() != BinaryOperatorKind.MINUS && lhs.toString().equals(part.expression().toString())) {
                matchingIndex = i;
                continue;
            }

            rightSide.add(part);
        }

        // If the lhs does not occur in the rhs, just return
        if (matchingIndex == -1 || rightSide.isEmpty()) {
            return ctAssignment;
        }

        // If the operator (or type for strings) is not commutative, the matching part must be
        // the first element, if it is not the simplification would be wrong, for example:
        // str1 = str2 + str1 + str3;
        // can not be optimized to
        // str1 += str2 + str3;
        //
        // If the variables were numbers, this would be okay to do. So the position does not matter in a sum.

        if (matchingIndex != 0 && !isSum(ctBinaryOperator) && (!isCommutative(operator) || !isCommutativeOperation(ctBinaryOperator))) {
            return ctAssignment;
        }

        // `s = s + 1 + 2` is not `s += 1 + 2`, one of the first two added operands must be a string
        if (!isCommutativeOperation(ctBinaryOperator)
            && rightSide.size() > 1
            && rightSide.stream().limit(2).allMatch(part -> isCommutativeType(part.expression()))) {
            return ctAssignment;
        }

        // the first remaining operand decides the operator of a sum
        BinaryOperatorKind assignmentOperator = isSum(ctBinaryOperator) ? rightSide.getFirst().operator() : operator;
        if (assignmentOperator == BinaryOperatorKind.MINUS || assignmentOperator == BinaryOperatorKind.DIV) {
            rightSide.replaceAll(Operand::invert);
        }

        // `product *= a * b` would multiply `int a` and `int b` as `int`, which can overflow. In
        // `product = product * a * b` they are multiplied as `long`, so the first operand gets a cast:
        // `product *= (long) a * b`. In `product = a * b * product` they are already multiplied as `int`.
        CtTypeReference<?> lhsType = ExpressionUtil.getExpressionType(lhs).unbox();
        if (matchingIndex < rightSide.size() && needsCastOfFirstOperand(operator, lhsType, rightSide)) {
            Operand first = rightSide.getFirst();
            CtExpression<?> castOperand = ExpressionUtil.castExpression(lhsType, first.expression().clone());
            rightSide.set(0, new Operand(first.operator(), castOperand));
        }

        return FactoryUtil.createOperatorAssignment(
            lhs,
            joinCtBinaryOperator(rightSide),
            assignmentOperator
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtAssignment<?, ?>>() {
            @Override
            public void process(CtAssignment<?, ?> assignment) {
                if (!assignment.getPosition().isValidPosition() || assignment.isImplicit()) {
                    return;
                }

                if (assignment instanceof CtOperatorAssignment<?, ?>) {
                    // already an operator assignment, so skip it
                    return;
                }

                var simplifiedExpr = foldCtAssignment(assignment);

                if (simplifiedExpr instanceof CtOperatorAssignment<?,?>) {
                    addLocalProblem(
                        assignment,
                        new LocalizedMessage(
                            "common-reimplementation",
                            Map.of("suggestion", simplifiedExpr)
                        ),
                        ProblemType.USE_OPERATOR_ASSIGNMENT
                    );
                }
            }
        });
    }
}
