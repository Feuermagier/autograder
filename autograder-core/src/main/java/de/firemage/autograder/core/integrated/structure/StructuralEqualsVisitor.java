package de.firemage.autograder.core.integrated.structure;

import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.VariableUtil;
import de.firemage.autograder.core.integrated.CoreUtil;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.path.CtRole;
import spoon.support.visitor.equals.EqualsVisitor;

import java.util.LinkedHashSet;
import java.util.SequencedSet;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class StructuralEqualsVisitor extends EqualsVisitor {
    private static final boolean IS_IN_DEBUG_MODE = CoreUtil.isInDebugMode();
    private static final Set<CtRole> ALLOWED_MISMATCHING_ROLES = Set.of(
        // allow mismatching comments
        CtRole.COMMENT, CtRole.COMMENT_CONTENT, CtRole.COMMENT_TAG, CtRole.COMMENT_TYPE
    );

    /**
     * Allows elements to differ in name if they are local variables, fields, parameters or catch variables.
     */
    public static final BiPredicate<CtRole, Object> ALLOW_NAME_DIFFERENCE = (CtRole role, Object element) ->
        role == CtRole.NAME && CoreUtil.isInstanceOfAny(element, CtLocalVariable.class, CtField.class, CtParameter.class, CtCatchVariable.class);

    /**
     * Allows elements to differ in a binary expression if the difference could be refactored into a separate method.
     */
    public static final BiPredicate<CtRole, Object> ALLOW_REFACTORABLE_DIFFERENCE = (CtRole role, Object element) -> {
        if (role != CtRole.LEFT_OPERAND && role != CtRole.RIGHT_OPERAND) {
            return false;
        }

        return element instanceof CtExpression<?> ctExpression && ExpressionUtil.isConstantExpressionOr(ctExpression, e -> {
            // in addition to constant expressions, it is also okay to access parameters (if they have not been modified in the method)
            if (e instanceof CtVariableRead<?> ctVariableRead) {
                CtVariable<?> ctVariable = VariableUtil.getVariableDeclaration(ctVariableRead.getVariable());
                return ctVariable instanceof CtParameter<?> ctParameter && VariableUtil.isEffectivelyFinal(ctParameter);
            }

            // Static calls are allowed even if their result might change, to still find the duplicate code around them.
            // Their arguments have already been checked.
            return e instanceof CtInvocation<?> ctInvocation && ctInvocation.getExecutable().isStatic();
        });
    };

    private final SequencedSet<Difference> differences;
    private final Predicate<? super Difference> isAllowedDifference;

    public record Difference(CtRole role, Object left, Object right) {}

    public static SequencedSet<Difference> findDifferences(CtElement left, CtElement right, BiPredicate<? super CtRole, Object> isAllowedDifference) {
        var visitor = new StructuralEqualsVisitor(onLeftSide(isAllowedDifference));
        visitor.checkEquals(left, right);
        return visitor.differences();
    }

    public StructuralEqualsVisitor(Predicate<? super Difference> isAllowedDifference) {
        this.differences = new LinkedHashSet<>();
        this.isAllowedDifference = isAllowedDifference;
    }

    public static boolean equals(CtElement left, CtElement right, BiPredicate<? super CtRole, Object> isAllowedDifference) {
        boolean result = equals(left, right, onLeftSide(isAllowedDifference));

        // If two objects are equal according to the equals(Object) method, then calling
        // the hashCode method on each of the two objects must produce the same integer result.
        if (IS_IN_DEBUG_MODE && result) {
            int leftHashCode = StructuralHashCodeVisitor.computeHashCode(left, isAllowedDifference);
            int rightHashCode = StructuralHashCodeVisitor.computeHashCode(right, isAllowedDifference);

            if (leftHashCode != rightHashCode) {
                throw new IllegalStateException("StructuralHashCode is wrong for the equal objects: %s (hashCode=%d), %s (hashCode=%d)".formatted(left, leftHashCode, right, rightHashCode));
            }
        }

        return result;
    }

    public static boolean equals(CtElement left, CtElement right, Predicate<? super Difference> isAllowedDifference) {
        return new StructuralEqualsVisitor(isAllowedDifference).checkEquals(left, right);
    }

    static Predicate<Difference> onLeftSide(BiPredicate<? super CtRole, Object> isAllowedDifference) {
        return difference -> isAllowedDifference.test(difference.role(), difference.left());
    }

    static boolean isIgnored(CtRole role) {
        return role != null && ALLOWED_MISMATCHING_ROLES.contains(role);
    }

    @Override
    protected boolean fail(CtRole role, Object element, Object other) {
        Difference difference = new Difference(role, element, other);
        this.differences.add(difference);

        // NOTE: element might be a collection of CtElements
        if (isIgnored(role) || this.isAllowedDifference.test(difference)) {
            return false;
        }

        this.isNotEqual = true;
        this.notEqualRole = role;
        this.notEqualElement = element;
        this.notEqualOther = other;

        return true;
    }

    /**
     * Returns the differences between the two elements.
     *
     * @return the differences
     */
    public SequencedSet<Difference> differences() {
        return new LinkedHashSet<>(this.differences);
    }
}
