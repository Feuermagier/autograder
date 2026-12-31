package de.firemage.autograder.core.integrated;

import de.firemage.autograder.core.check.api.UseEnumValues;
import de.firemage.autograder.core.integrated.evaluator.Evaluator;
import de.firemage.autograder.core.integrated.evaluator.fold.FoldUtils;
import de.firemage.autograder.core.integrated.evaluator.fold.InlineVariableRead;
import de.firemage.autograder.core.integrated.evaluator.fold.RemoveRedundantCasts;
import spoon.reflect.CtModel;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtArrayRead;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtConditional;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtTextBlock;
import spoon.reflect.code.CtThisAccess;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.code.CtUnaryOperator;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.code.LiteralBase;
import spoon.reflect.code.UnaryOperatorKind;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtRecord;
import spoon.reflect.declaration.CtTypedElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.eval.PartialEvaluator;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.CtScanner;
import spoon.reflect.visitor.filter.TypeFilter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;

public final class ExpressionUtil {
    // Types whose static methods have no side effect and return an equal value that can not be modified for the
    // same arguments. The value of each type lists its methods which do not.
    // A test ensures that no type of java.lang, java.util and the sub packages function, regex and stream is forgotten.
    static final Map<Class<?>, Set<String>> TYPES_WITH_CONSTANT_STATIC_METHODS = Map.ofEntries(
        Map.entry(String.class, Set.of()),
        Map.entry(Character.class, Set.of("toChars")),
        Map.entry(Boolean.class, Set.of("getBoolean")),
        Map.entry(Byte.class, Set.of()),
        Map.entry(Short.class, Set.of()),
        Map.entry(Integer.class, Set.of("getInteger")),
        Map.entry(Long.class, Set.of("getLong")),
        Map.entry(Float.class, Set.of()),
        Map.entry(Double.class, Set.of()),
        Map.entry(Math.class, Set.of("random")),
        Map.entry(List.class, Set.of()),
        Map.entry(Set.class, Set.of()),
        Map.entry(Map.class, Set.of()),
        Map.entry(Map.Entry.class, Set.of()),
        Map.entry(Optional.class, Set.of()),
        Map.entry(OptionalInt.class, Set.of()),
        Map.entry(OptionalLong.class, Set.of()),
        Map.entry(OptionalDouble.class, Set.of())
    );

    // Instance methods which only read their object. A test ensures that they exist.
    static final Map<Class<?>, Set<String>> READ_ONLY_METHODS = Map.of(
        String.class, Set.of("charAt", "length"),
        List.class, Set.of("get", "size"),
        Map.class, Set.of("get"),
        Map.Entry.class, Set.of("getKey", "getValue")
    );

    // How many own methods are followed into each other, which prevents endless recursion
    private static final int MAX_FOLLOWED_METHODS = 5;

    private ExpressionUtil() {
    }

    public static Optional<CtTypeReference<?>> isToStringCall(CtExpression<?> expression) {
        if (!TypeUtil.isString(expression.getType())) {
            return Optional.empty();
        }

        if (expression instanceof CtInvocation<?> invocation &&
            MethodUtil.isSignatureEqualTo(invocation.getExecutable(), String.class, "toString")) {
            return Optional.of(ExpressionUtil.getExpressionType(invocation.getTarget()));
        } else {
            return Optional.empty();
        }
    }

    public static boolean isStringLiteral(CtExpression<?> expression, String value) {
        return expression instanceof CtLiteral<?> literal && literal.getValue() != null &&
            literal.getValue().equals(value);
    }

    public static boolean isNullLiteral(CtExpression<?> expression) {
        return resolveConstant(expression) instanceof CtLiteral<?> literal && literal.getValue() == null;
    }

    public static boolean isIntegerLiteral(CtExpression<?> expression, int value) {
        return expression instanceof CtLiteral<?> literal && literal.getValue().equals(value);
    }

    public static boolean isBoolean(CtTypedElement<?> ctTypedElement) {
        CtTypeReference<?> ctTypeReference = ctTypedElement.getType();
        return ctTypeReference != null && TypeUtil.isTypeEqualTo(ctTypeReference, boolean.class, Boolean.class);
    }

    /**
     * Whether the operator compares its operands, like {@code ==} or {@code <}.
     *
     * @param kind the operator
     * @return true if it is {@code ==}, {@code !=}, {@code <}, {@code <=}, {@code >} or {@code >=}
     */
    public static boolean isComparison(BinaryOperatorKind kind) {
        return switch (kind) {
            case EQ, NE, LT, LE, GT, GE -> true;
            default -> false;
        };
    }

    public static long countBooleanOperators(CtExpression<?> expression) {
        return expression.getElements(new TypeFilter<>(CtBinaryOperator.class)).stream()
            .filter(operator -> switch (operator.getKind()) {
                case AND, OR -> true;
                case BITAND, BITOR, BITXOR -> isBoolean(operator);
                default -> false;
            })
            .count();
    }

    public static Optional<Boolean> tryGetBooleanLiteral(CtExpression<?> expression) {
        if (resolveConstant(expression) instanceof CtLiteral<?> literal
            && literal.getValue() != null
            && isBoolean(literal)) {

            return Optional.of((Boolean) literal.getValue());
        } else {
            return Optional.empty();
        }
    }

    public static Optional<String> tryGetStringLiteral(CtExpression<?> expression) {
        if (resolveConstant(expression) instanceof CtLiteral<?> literal
            && literal.getValue() != null
            && TypeUtil.isTypeEqualTo(literal.getType(), String.class)) {

            return Optional.of((String) literal.getValue());
        } else {
            return Optional.empty();
        }
    }

    // equals impl of CtLiteral seems to be broken
    public static boolean areLiteralsEqual(
        CtLiteral<?> left,
        CtLiteral<?> right
    ) {
        if (left == null && right == null) {
            return true;
        } else if (left == null || right == null) {
            return false;
        }

        if (left.getValue() == null) {
            return right.getValue() == null;
        } else if (right.getValue() == null) {
            return false;
        }

        if (left.getValue() instanceof Character l && right.getValue() instanceof Character r) {
            return l.equals(r);
        } else if (left.getValue() instanceof Number l && right.getValue() instanceof Character r) {
            return l.intValue() == (int) r;
        } else if (left.getValue() instanceof Character l && right.getValue() instanceof Number r) {
            return (int) l == r.intValue();
        }

        if (!(left.getValue() instanceof Number valLeft)
            || !(right.getValue() instanceof Number valRight)) {
            return left.getValue() == right.getValue() || left.getValue().equals(right.getValue());
        }

        if (valLeft instanceof Float || valLeft instanceof Double || valRight instanceof Float
            || valRight instanceof Double) {
            return valLeft.doubleValue() == valRight.doubleValue();
        }

        return valLeft.longValue() == valRight.longValue();
    }

    public static List<CtExpression<?>> getElementsOfExpression(CtExpression<?> ctExpression) {
        var supportedCollections = Stream.of(
            List.class,
            java.util.Set.class,
            java.util.Collection.class
        ).map((Class<?> e) -> ctExpression.getFactory().Type().createReference(e));

        List<CtExpression<?>> result = new ArrayList<>();

        CtTypeReference<?> expressionType = ctExpression.getType();
        if (supportedCollections.noneMatch(ty -> ty.equals(expressionType) || expressionType.isSubtypeOf(ty))) {
            return result;
        }

        if (ctExpression instanceof CtInvocation<?> ctInvocation
            && ctInvocation.getTarget() instanceof CtTypeAccess<?>) {
            CtExecutableReference<?> ctExecutableReference = ctInvocation.getExecutable();
            if (ctExecutableReference.getSimpleName().equals("of")) {
                result.addAll(ctInvocation.getArguments());
            }
        }

        return result;
    }

    public static <T> CtLiteral<T> minimumValue(CtLiteral<T> ctLiteral) {
        CtLiteral result = ctLiteral.getFactory().createLiteral();
        result.setBase(LiteralBase.DECIMAL);
        result.setType(ctLiteral.getType().clone());

        // - byte
        // - short
        // - int
        // - long
        // - float
        // - double
        // - boolean
        // - char

        Object value = ctLiteral.getValue();
        Map<Class<?>, Object> minimumValueMapping = Map.ofEntries(
            Map.entry(byte.class, Byte.MIN_VALUE),
            Map.entry(Byte.class, Byte.MIN_VALUE),
            Map.entry(short.class, Short.MIN_VALUE),
            Map.entry(Short.class, Short.MIN_VALUE),
            Map.entry(int.class, Integer.MIN_VALUE),
            Map.entry(Integer.class, Integer.MIN_VALUE),
            Map.entry(long.class, Long.MIN_VALUE),
            Map.entry(Long.class, Long.MIN_VALUE),
            Map.entry(float.class, Float.MIN_VALUE),
            Map.entry(Float.class, Float.MIN_VALUE),
            Map.entry(double.class, Double.MIN_VALUE),
            Map.entry(Double.class, Double.MIN_VALUE),
            Map.entry(boolean.class, false),
            Map.entry(Boolean.class, false),
            Map.entry(char.class, Character.MIN_VALUE),
            Map.entry(Character.class, Character.MIN_VALUE)
        );

        result.setValue(minimumValueMapping.get(value.getClass()));

        return result;
    }

    public static <T> CtLiteral<T> maximumValue(CtLiteral<T> ctLiteral) {
        CtLiteral result = ctLiteral.getFactory().createLiteral();
        result.setBase(LiteralBase.DECIMAL);
        result.setType(ctLiteral.getType().clone());

        // - byte
        // - short
        // - int
        // - long
        // - float
        // - double
        // - boolean
        // - char

        Object value = ctLiteral.getValue();
        Map<Class<?>, Object> maximumValueMapping = Map.ofEntries(
            Map.entry(byte.class, Byte.MAX_VALUE),
            Map.entry(Byte.class, Byte.MAX_VALUE),
            Map.entry(short.class, Short.MAX_VALUE),
            Map.entry(Short.class, Short.MAX_VALUE),
            Map.entry(int.class, Integer.MAX_VALUE),
            Map.entry(Integer.class, Integer.MAX_VALUE),
            Map.entry(long.class, Long.MAX_VALUE),
            Map.entry(Long.class, Long.MAX_VALUE),
            Map.entry(float.class, Float.MAX_VALUE),
            Map.entry(Float.class, Float.MAX_VALUE),
            Map.entry(double.class, Double.MAX_VALUE),
            Map.entry(Double.class, Double.MAX_VALUE),
            Map.entry(boolean.class, true),
            Map.entry(Boolean.class, true),
            Map.entry(char.class, Character.MAX_VALUE),
            Map.entry(Character.class, Character.MAX_VALUE)
        );

        result.setValue(maximumValueMapping.get(value.getClass()));

        return result;
    }

    /**
     * Swaps the operands of a binary operator.
     *
     * @param ctBinaryOperator the operator to swap, can be of any kind
     * @return the cloned version with the operands swapped or the given operator if it is not supported
     * @param <T> the type the operator evaluates to
     */
    @SuppressWarnings({"unchecked","rawtypes"})
    public static <T> CtBinaryOperator<T> swapCtBinaryOperator(CtBinaryOperator<T> ctBinaryOperator) {
        CtBinaryOperator result = ctBinaryOperator.clone();

        CtExpression<?> left = result.getLeftHandOperand();
        CtExpression<?> right = result.getRightHandOperand();

        // NOTE: this only implements a few cases, for other non-commutative operators, this will break code
        result.setKind(switch (ctBinaryOperator.getKind()) {
            // a < b => b > a
            case LT -> BinaryOperatorKind.GT;
            // a <= b => b >= a
            case LE -> BinaryOperatorKind.GE;
            // a >= b => b <= a
            case GE -> BinaryOperatorKind.LE;
            // a > b => b < a
            case GT -> BinaryOperatorKind.LT;
            default -> ctBinaryOperator.getKind();
        });

        // swap the left and right
        result.setLeftHandOperand(right);
        result.setRightHandOperand(left);

        return result;
    }

    /**
     * Replaces {@link spoon.reflect.code.CtVariableRead} in the provided expression if they are effectively final
     * and their value is known.
     *
     * @param ctExpression the expression to resolve. If it is {@code null}, then {@code null} is returned
     * @return the resolved expression. It will be cloned and detached from the {@link CtModel}
     * @param <T> the type of the expression
     */
    public static <T> CtExpression<T> resolveConstant(CtExpression<T> ctExpression) {
        if (ctExpression == null) return null;

        Evaluator evaluator = new Evaluator(InlineVariableRead.create(true));

        return evaluator.evaluate(ctExpression);
    }

    /**
     * Converts a binary operator like &lt; to &lt;= or > to >= and adjusts the operands accordingly
     * to make finding patterns on them easier by not having to special-case them. Additionally,
     * one can specify a predicate to swap the operands if necessary. For example, to ensure that
     * a literal is always on the right-hand side.
     *
     * @param shouldSwap the left and right hands are passed to it, and it should return true if they should be swapped and false if nothing should be changed
     * @param ctBinaryOperator the operator to normalize, can be of any kind
     * @return the normalized operator or the given operator if it is not supported
     * @param <T> the type the operator evaluates to
     */
    public static <T> CtBinaryOperator<T> normalizeBy(
        BiPredicate<? super CtExpression<?>, ? super CtExpression<?>> shouldSwap,
        CtBinaryOperator<T> ctBinaryOperator
    ) {
        CtExpression<?> left = ctBinaryOperator.getLeftHandOperand();
        CtExpression<?> right = ctBinaryOperator.getRightHandOperand();

        BinaryOperatorKind operator = ctBinaryOperator.getKind();

        CtBinaryOperator<T> result = ctBinaryOperator.clone();
        result.setKind(operator);
        result.setLeftHandOperand(left.clone());
        result.setRightHandOperand(right.clone());

        // check if the left and right have to be swapped. To do that, the operator must be inverted:
        // a <= b => b >= a
        // a < b => b > a
        // a >= b => b <= a
        // a > b => b < a
        //
        // ^ in this example it is expected that the b should be on the left
        if (shouldSwap.test(left, right)) {
            result = swapCtBinaryOperator(result);
        }

        // in this step < and > are adjusted to <= and >= :
        // a < b => a <= b - 1
        // a > b => a >= b + 1

        return ExpressionUtil.normalize(result);
    }

    /**
     * Converts a binary operator like 'a < b' to 'a <= b - 1' or 'a > b' to 'a >= b + 1'.
     *
     * @param ctBinaryOperator the operator to normalize, can be of any kind
     * @return the normalized operator or the given operator if it is not supported
     * @param <T> the type the operator evaluates to
     */
    private static <T> CtBinaryOperator<T> normalize(CtBinaryOperator<T> ctBinaryOperator) {
        // the following primitive types exist:
        // - byte
        // - short
        // - int
        // - long
        // - float
        // - double
        // - boolean
        // - char
        //
        // of those the following are not `Number`:
        // - boolean
        // - char

        if (!Set.of(BinaryOperatorKind.LT, BinaryOperatorKind.GT).contains(ctBinaryOperator.getKind())
            || !ExpressionUtil.getExpressionType(ctBinaryOperator.getRightHandOperand()).isPrimitive()) {
            return ctBinaryOperator;
        }

        // the literal to add/subtract. Simply setting it to 1 is not enough, because
        // 1 is of type int and the other side might for example be a double or float
        CtLiteral step = ctBinaryOperator.getFactory().Core().createLiteral();

        Predicate<CtTypeReference<?>> isCharacter = ty -> TypeUtil.isTypeEqualTo(ty, char.class, java.lang.Character.class);
        if (isCharacter.test(ExpressionUtil.getExpressionType(ctBinaryOperator.getRightHandOperand()))) {
            // for character use an integer literal
            step.setValue((char) 1);
            step.setType(ctBinaryOperator.getFactory().Type().characterPrimitiveType());
        } else {
            // this assumes that < and > are only used with numbers
            step.setValue(FoldUtils.convert(ExpressionUtil.getExpressionType(ctBinaryOperator.getRightHandOperand()), ((Number) 1).doubleValue()));
            step.setType(ExpressionUtil.getExpressionType(ctBinaryOperator.getRightHandOperand()));
        }

        CtBinaryOperator<T> result = ctBinaryOperator.clone();
        if (ctBinaryOperator.getKind() == BinaryOperatorKind.LT) {
            // <lhs> < <rhs> => <lhs> <= <rhs> - 1
            result.setKind(BinaryOperatorKind.LE);
            result.setRightHandOperand(FactoryUtil.createBinaryOperator(
                ctBinaryOperator.getRightHandOperand(),
                step,
                BinaryOperatorKind.MINUS
            ));
        } else if (ctBinaryOperator.getKind() == BinaryOperatorKind.GT) {
            // <lhs> > <rhs> => <lhs> >= <rhs> + 1
            result.setKind(BinaryOperatorKind.GE);
            result.setRightHandOperand(FactoryUtil.createBinaryOperator(
                ctBinaryOperator.getRightHandOperand(),
                step,
                BinaryOperatorKind.PLUS
            ));
        }

        // simplify the resulting operator
        result.setLeftHandOperand(ExpressionUtil.resolveCtExpression(result.getLeftHandOperand()));
        // if the operand was a literal, it might have been promoted
        if (result.getLeftHandOperand() instanceof CtLiteral<?> ctLiteral) {
            result.setLeftHandOperand(ExpressionUtil.castLiteral(
                ExpressionUtil.getExpressionType(ctBinaryOperator.getLeftHandOperand()),
                ctLiteral
            ));
        }

        result.setRightHandOperand(ExpressionUtil.resolveCtExpression(result.getRightHandOperand()));
        if (result.getRightHandOperand() instanceof CtLiteral<?> ctLiteral) {
            result.setRightHandOperand(ExpressionUtil.castLiteral(
                ExpressionUtil.getExpressionType(ctBinaryOperator.getRightHandOperand()),
                ctLiteral
            ));
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    public static <T> CtExpression<T> negate(CtExpression<T> ctExpression) {
        // !(!(a)) => a
        if (ctExpression instanceof CtUnaryOperator<T> ctUnaryOperator && ctUnaryOperator.getKind() == UnaryOperatorKind.NOT) {
            return (CtExpression<T>) ctUnaryOperator.getOperand();
        }

        if (ctExpression instanceof CtBinaryOperator<T> ctBinaryOperator) {
            CtBinaryOperator<T> result = ctBinaryOperator.clone();
            switch (ctBinaryOperator.getKind()) {
                // !(a == b) -> a != b
                case EQ -> {
                    result.setKind(BinaryOperatorKind.NE);
                    return result;
                }
                // !(a != b) -> a == b
                //
                // a | b | a ^ b
                // 0 | 0 |   0
                // 0 | 1 |   1
                // 1 | 0 |   1
                // 1 | 1 |   0
                // => !(a ^ b) -> a == b
                case NE, BITXOR -> {
                    result.setKind(BinaryOperatorKind.EQ);
                    return result;
                }
                // !(a && b) -> !a || !b
                case AND -> {
                    result.setKind(BinaryOperatorKind.OR);
                    result.setLeftHandOperand(negate(result.getLeftHandOperand()));
                    result.setRightHandOperand(negate(result.getRightHandOperand()));
                    return result;
                }
                // !(a || b) -> !a && !b
                case OR -> {
                    result.setKind(BinaryOperatorKind.AND);
                    result.setLeftHandOperand(negate(result.getLeftHandOperand()));
                    result.setRightHandOperand(negate(result.getRightHandOperand()));
                    return result;
                }
                case GE, GT, LE, LT -> {
                    // Opposite relational operators are only complements for integral operands because of NaN.
                    if (isIntegral(ctBinaryOperator.getLeftHandOperand()) && isIntegral(ctBinaryOperator.getRightHandOperand())) {
                        result.setKind(switch (ctBinaryOperator.getKind()) {
                            case GE -> BinaryOperatorKind.LT;
                            case GT -> BinaryOperatorKind.LE;
                            case LE -> BinaryOperatorKind.GT;
                            case LT -> BinaryOperatorKind.GE;
                            default -> throw new IllegalStateException("Expected a relational operator");
                        });
                        return result;
                    }
                }
            }
        }

        return FactoryUtil.createUnaryOperator(UnaryOperatorKind.NOT, ctExpression.clone());
    }

    private static boolean isIntegral(CtExpression<?> expression) {
        CtTypeReference<?> type = getExpressionType(expression);
        return type != null && TypeUtil.isTypeEqualTo(type.unbox(), byte.class, short.class, char.class, int.class, long.class);
    }

    public static <T> CtExpression<T> resolveCtExpression(CtExpression<T> ctExpression) {
        if (ctExpression == null) return null;

        // Spoon's partiallyEvaluate is broken, not configurable, and fixing it would be too much work.
        // Therefore, we use our own implementation.
        PartialEvaluator evaluator = new Evaluator();

        return evaluator.evaluate(ctExpression);
    }

    public static <T> CtExpression<T> castExpression(Class<T> targetType, CtExpression<?> ctExpression) {
        return castExpression(ctExpression.getFactory().Type().createReference(targetType), ctExpression);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T, R> CtLiteral<R> castLiteral(CtTypeReference<R> type, CtLiteral<T> literal) {
        CtLiteral result = literal.clone();
        result.setType(type.clone());

        // casting a primitive to a string:
        if (TypeUtil.isTypeEqualTo(type, String.class) && literal.getType().isPrimitive()) {
            result.setValue(literal.getValue().toString());
            return result;
        }

        // It is not possible to cast an Integer to a Double directly, which is a problem.
        CtTypeReference<?> targetType = type.unbox();
        if (targetType.isPrimitive()) {
            // the FoldUtils.convert method only works for Number -> Number conversions
            if (TypeUtil.isSubtypeOf(targetType.box(), Number.class)) {
                // for instances of Number, one can use the convert method:
                if (literal.getValue() instanceof Number number) {
                    result.setValue(FoldUtils.convert(type, number));
                } else {
                    // primitive types that do not implement Number are:
                    // boolean, char

                    // NOTE: it does not make sense to cast a boolean to any other primitive type
                    if (literal.getValue() instanceof Character character) {
                        result.setValue(FoldUtils.convert(type, (int) character));
                    }
                }
            }

            if (TypeUtil.isTypeEqualTo(targetType, char.class)) {
                if (literal.getValue() instanceof Number number) {
                    result.setValue((char) number.intValue());
                } else {
                    result.setValue((char) literal.getValue());
                }
            } else if (TypeUtil.isTypeEqualTo(targetType, boolean.class)) {
                result.setValue((boolean) literal.getValue());
            }
        } else {
            result.setValue(type.getActualClass().cast(literal.getValue()));
        }

        return result;
    }

    // returns the type of the expression after applying the type casts
    public static <T> CtTypeReference<?> getExpressionType(CtExpression<T> ctExpression) {
        CtTypeReference<?> result = ctExpression.getType();

        List<CtTypeReference<?>> typeCasts = ctExpression.getTypeCasts();
        if (!typeCasts.isEmpty()) {
            return typeCasts.getFirst();
        }

        return result;
    }

    // a cast needs parentheses to be the receiver of a call: ((List<String>) names).contains(value)
    public static String toReceiverString(CtExpression<?> ctExpression) {
        if (ctExpression.getTypeCasts().isEmpty()) {
            return ctExpression.toString();
        }

        return "(%s)".formatted(ctExpression);
    }

    @SuppressWarnings("unchecked")
    public static <T, E extends CtExpression<T>> E castExpression(CtTypeReference<T> type, CtExpression<?> ctExpression) {
        // no need to cast if the type is the same
        if (getExpressionType(ctExpression).equals(type)) {
            return (E) ctExpression;
        }

        List<CtTypeReference<?>> typeCasts = new ArrayList<>(ctExpression.getTypeCasts());
        typeCasts.add(0, type.clone());
        ctExpression.setTypeCasts(typeCasts);

        return (E) RemoveRedundantCasts.removeRedundantCasts(ctExpression);
    }

    /**
     * Checks if the given expression is a constant expression, or it satisfies the given predicate.
     *
     * @param expr the expression to check
     * @param isAllowedExpression checks if the expression is allowed to be non-constant
     * @return true if the expression is a constant expression, or it satisfies the given predicate, false otherwise
     * @param <T> the type of the expression
     */
    public static <T> boolean isConstantExpressionOr(CtExpression<T> expr, Predicate<? super CtExpression<?>> isAllowedExpression) {
        var visitor = new CtScanner() {
            private boolean isConstant;
            private boolean isDone;

            private static <T> boolean isConstantVariableRead(CtExpression<T> expression) {
                if (!(expression instanceof CtVariableRead<T> ctVariableRead)) {
                    return false;
                }
                CtVariable<?> ctVariable = VariableUtil.getVariableDeclaration(ctVariableRead.getVariable());

                if (ctVariable == null) {
                    return false;
                }

                return VariableUtil.getEffectivelyFinalExpression(ctVariable).orElse(null) instanceof CtLiteral<?>;
            }

            // use the exit instead of the enter method, so it checks the deepest nodes first.
            // This way, one can assume that when a <left> <op> <right> expression is encountered,
            // the <left> and <right> are already guaranteed to be constant.
            @Override
            protected void exit(CtElement ctElement) {
                if (!(ctElement instanceof CtExpression<?> expression) || this.isDone) {
                    return;
                }

                // Of all the Subinterfaces of CtExpression, these are irrelevant:
                // - CtAnnotation
                // - CtAnnotationFieldAccess
                // - CtOperatorAssignment
                // - CtArrayWrite
                // - CtArrayAccess
                // - CtFieldWrite
                // - CtFieldAccess
                // - CtVariableAccess
                // - CtVariableWrite
                // - CtCodeSnippetExpression (should never be encountered)
                //
                // these might be constant expressions, depending on more context:
                // - CtArrayRead
                // - CtAssignment
                // - CtConstructorCall
                // - CtExecutableReferenceExpression
                // - CtLambda
                // - CtNewArray
                // - CtNewClass
                // - CtSuperAccess
                // - CtSwitchExpression
                // - CtTargetedExpression
                // - CtThisAccess
                // - CtTypePattern
                //
                // and these are the relevant ones:
                // - CtLiteral
                // - CtUnaryOperator (increment and decrement are not constant, because their operand is a write)
                // - CtBinaryOperator
                // - CtFieldRead (if the field itself is static and final)
                // - CtInvocation (if the method is static, known to be constant and all arguments are constant expressions)
                // - CtTextBlock
                // - CtConditional (ternary operator)
                // - CtTypeAccess

                if (CoreUtil.isInstanceOfAny(
                    expression,
                    CtUnaryOperator.class,
                    CtBinaryOperator.class,
                    CtTextBlock.class,
                    CtConditional.class,
                    CtTypeAccess.class,
                    CtLiteral.class
                )) {
                    this.isConstant = true;
                    return;
                }

                if (expression instanceof CtInvocation<?> ctInvocation && ExpressionUtil.isConstantStaticCall(ctInvocation)) {
                    // the arguments and target of the invocation have already been visited and all of them work in a constant context
                    // -> the invocation would work in a constant context as well
                    this.isConstant = true;
                    return;
                }

                if (ExpressionUtil.isEnumValue(expression)) {
                    this.isConstant = true;
                    return;
                }

                if (isConstantVariableRead(expression) || isAllowedExpression.test(expression)) {
                    this.isConstant = true;
                } else {
                    this.isConstant = false;
                    this.isDone = true;
                }
            }
        };

        expr.accept(visitor);

        return visitor.isConstant;
    }

    /**
     * Checks if evaluating the expression has no side effects. Its value can still change between two evaluations.
     *
     * @param expression the expression to check
     * @return true if the expression is known to have no side effects, false otherwise
     */
    public static boolean isSideEffectFree(CtExpression<?> expression) {
        return isSideEffectFree(expression, MAX_FOLLOWED_METHODS);
    }

    private static boolean isSideEffectFree(CtExpression<?> expression, int followableMethods) {
        return isConstantExpressionOr(expression, part -> switch (part) {
            case CtVariableRead<?> _, CtArrayRead<?> _, CtThisAccess<?> _ -> true;
            case CtInvocation<?> invocation ->
                isReadOnlyJdkCall(invocation) || isReadOnlyMethodCall(invocation, followableMethods);
            default -> false;
        });
    }

    private static boolean isReadOnlyJdkCall(CtInvocation<?> invocation) {
        CtExecutableReference<?> executable = invocation.getExecutable();

        return READ_ONLY_METHODS.entrySet()
            .stream()
            .anyMatch(entry -> TypeUtil.isTypeEqualTo(executable.getDeclaringType(), entry.getKey())
                && entry.getValue().contains(executable.getSimpleName()));
    }

    private static boolean isReadOnlyMethodCall(CtInvocation<?> invocation, int followableMethods) {
        if (!(invocation.getExecutable().getExecutableDeclaration() instanceof CtMethod<?> method)) {
            return false;
        }
        // accessors generated for records have no source code to look at
        if (method.isImplicit()) {
            return method.getDeclaringType() instanceof CtRecord;
        }
        if (followableMethods == 0) {
            return false;
        }

        List<CtStatement> statements = StatementUtil.getEffectiveStatements(method.getBody());
        return statements.size() == 1
            && statements.getFirst() instanceof CtReturn<?> ctReturn
            && !MethodUtil.isOverriddenMethod(method)
            && isSideEffectFree(ctReturn.getReturnedExpression(), followableMethods - 1);
    }

    private static boolean isConstantStaticCall(CtAbstractInvocation<?> ctInvocation) {
        CtExecutableReference<?> executable = ctInvocation.getExecutable();

        return executable.isStatic() && TYPES_WITH_CONSTANT_STATIC_METHODS.entrySet()
            .stream()
            .anyMatch(entry -> TypeUtil.isTypeEqualTo(executable.getDeclaringType(), entry.getKey())
                && !entry.getValue().contains(executable.getSimpleName()));
    }

    private static boolean isEnumValue(CtExpression<?> ctExpression) {
        return UseEnumValues.CtEnumFieldRead.of(ctExpression).isPresent();
    }
}
