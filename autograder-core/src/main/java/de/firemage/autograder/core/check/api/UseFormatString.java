package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.FactoryUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.TypeUtil;
import de.firemage.autograder.core.integrated.evaluator.Evaluator;
import de.firemage.autograder.core.integrated.evaluator.fold.ApplyCasts;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtTypeInformation;
import spoon.reflect.factory.TypeFactory;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.reflect.reference.CtTypeReference;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

@ExecutableCheck(reportedProblems = { ProblemType.USE_FORMAT_STRING })
public class UseFormatString extends IntegratedCheck {
    private static final int MIN_NUMBER_CONCATENATIONS = 3;
    private static final int MIN_NUMBER_LITERALS = 2;
    // A line is about 120 - 140 characters long. Assuming a relatively long constant name,
    // there remain around 70 characters for the string value.
    //
    // For longer string values one will split the string into multiple lines:
    //
    // "This is a very long string that is split into multiple lines"
    //     + " to make it more readable."
    //
    // Those should not be flagged.
    private static final int MAXIMUM_STRING_LENGTH_IN_LINE = 55;

    private List<CtExpression<?>> getFormatArgs(CtBinaryOperator<?> ctBinaryOperator) {
        List<CtExpression<?>> result = new ArrayList<>();

        CtExpression<?> left = ctBinaryOperator.getLeftHandOperand();
        CtExpression<?> right = ctBinaryOperator.getRightHandOperand();

        result.add(right);

        // a sum before the first string stays one argument
        while (left instanceof CtBinaryOperator<?> lhs && TypeUtil.isString(lhs.getType())) {
            result.add(lhs.getRightHandOperand());
            left = lhs.getLeftHandOperand();
        }

        result.add(left);

        Collections.reverse(result);

        return result;
    }

    private String getFormatPlaceholder(CtTypeReference<?> ctTypeReference) {
        // See https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/Formatter.html
        if (ctTypeReference.isPrimitive()) {
            return switch (ctTypeReference.getSimpleName()) {
                case "boolean" -> "%b";
                case "char" -> "%c";
                case "byte", "short", "int", "long" -> "%d";
                default -> "%s";
            };
        }

        return "%s";
    }

    // a % in the text must not be read as the start of a placeholder
    private static String escapeFormat(String text) {
        return text.replace("%", "%%");
    }

    private String buildFormattedString(TypeFactory typeFactory, Iterable<? extends CtExpression<?>> ctExpressions) {
        StringBuilder formatString = new StringBuilder();
        Collection<String> args = new ArrayList<>();

        for (CtExpression<?> ctExpression : ctExpressions) {
            if (ExpressionUtil.resolveConstant(ctExpression) instanceof CtLiteral<?> literal
                && literal.getValue() != null
                && TypeUtil.isTypeEqualTo(literal.getType(), java.lang.String.class)) {
                ctExpression = literal;
            }

            if (ctExpression instanceof CtLiteral<?> ctLiteral) {
                CtTypeInformation ctTypeInformation = ctLiteral.getType();
                if (ctLiteral.getValue() instanceof String value) {
                    // replace a system-dependant newline with %n
                    if (value.equals("\n")) {
                        formatString.append("%n");
                    } else {
                        formatString.append(escapeFormat(value));
                    }

                    // if the string ends with a %, the concatenation is likely used to build a format string
                    if (value.endsWith("%")) {
                        return null;
                    }
                } else if (ctTypeInformation.isPrimitive() && !ctTypeInformation.isArray()) {
                    // inline literals, the casts change the value: (char) 65 is 'A'
                    CtLiteral<?> castedLiteral = new Evaluator(ApplyCasts.onLiterals()).evaluate(ctLiteral);
                    formatString.append(escapeFormat(castedLiteral.getValue().toString()));
                } else if (ctLiteral.getValue() == null) {
                    // the null literal prints as the text null
                    formatString.append("null");
                }

                continue;
            }

            formatString.append(this.getFormatPlaceholder(ExpressionUtil.getExpressionType(ctExpression)));
            // a copy has no parent, so a sum is printed without parentheses
            args.add(ctExpression instanceof CtBinaryOperator<?> ? ctExpression.clone().toString() : ctExpression.toString());
        }

        // if the format string only contains literals, there is no benefit in using a format string:
        // "abc%n".formatted()
        if (args.isEmpty()) {
            return null;
        }

        // printing it as a literal adds the quotes and escapes the text
        CtLiteral<String> formatLiteral = FactoryUtil.makeLiteral(typeFactory.stringType(), formatString.toString());
        return "%s.formatted(%s)".formatted(formatLiteral.toString(), String.join(", ", args));
    }

    private CtExpression<?> resolveExpression(CtExpression<?> ctExpression) {
        TypeFactory typeFactory = ctExpression.getFactory().Type();

        // convert System.lineSeparator() to "\n" which will later be converted to %n
        if (ctExpression instanceof CtInvocation<?> ctInvocation
            && ctInvocation.getTarget() instanceof CtTypeAccess<?> ctTypeAccess
            // ensure the method is called on java.lang.System
            && TypeUtil.isTypeEqualTo(ctTypeAccess.getAccessedType(), java.lang.System.class)
            && MethodUtil.isSignatureEqualTo(
                ctInvocation.getExecutable(),
                typeFactory.stringType(),
                "lineSeparator"
            )) {
            return FactoryUtil.makeLiteral(typeFactory.stringType(), "\n");
        }

        // the casts are part of the type: (int) '\n' is 10 and not a newline
        if (ctExpression instanceof CtLiteral<?> ctLiteral
            && ctLiteral.getValue() instanceof Character character && character == '\n'
            && TypeUtil.isTypeEqualTo(ExpressionUtil.getExpressionType(ctLiteral), char.class)) {
            return FactoryUtil.makeLiteral(typeFactory.stringType(), "\n");
        }

        return ctExpression;
    }

    private void checkArgs(CtElement ctElement, Iterable<? extends CtExpression<?>> formatArgs, UnaryOperator<String> suggestion) {
        Collection<CtExpression<?>> args = new ArrayList<>();
        for (var expression : formatArgs) {
            args.add(this.resolveExpression(expression));
        }

        // skip concatenations with less than 3 arguments
        if (args.size() < MIN_NUMBER_CONCATENATIONS) {
            return;
        }

        String formattedString = this.buildFormattedString(ctElement.getFactory().Type(), args);
        if (formattedString == null) {
            return;
        }

        this.addLocalProblem(
            ctElement,
            new LocalizedMessage("use-format-string", Map.of("formatted", suggestion.apply(formattedString))),
            ProblemType.USE_FORMAT_STRING
        );
    }

    private void checkCtBinaryOperator(CtBinaryOperator<?> ctBinaryOperator) {
        // Do not visit nested binary operators
        //
        // For example this expression:
        // "a" + "b" + "c"
        //
        // will be represented in spoon as:
        // (("a" + "b") + "c")
        //
        // so we only want to visit the outermost binary operator
        if (ctBinaryOperator.getParent(CtBinaryOperator.class) != null) {
            return;
        }

        if (ctBinaryOperator.getKind() != BinaryOperatorKind.PLUS) {
            return;
        }

        // only visit binary operators that evaluate to a String
        // (should be guaranteed by the visitor) -> seems to not be guaranteed; replacing the throw by a return for now
        if (!TypeUtil.isString(ctBinaryOperator.getType())) {
            return;
        }

        List<CtExpression<?>> formatArgs = this.getFormatArgs(ctBinaryOperator);

        int numberOfLiterals = (int) formatArgs.stream().filter(ctExpression -> ExpressionUtil.resolveConstant(ctExpression) instanceof CtLiteral<?> literal && literal.getValue() != null).count();
        if (numberOfLiterals < MIN_NUMBER_LITERALS) {
            return;
        }

        this.checkArgs(ctBinaryOperator, formatArgs, suggestion -> suggestion);
    }

    private void checkCtInvocation(CtInvocation<?> ctInvocation) {
        // sb.append("a").append("b").append("c") instead of sb.append("abc")
        // same for sb.append("a").append(someVar) instead of sb.append("a%s", someVar)
        CtTypeReference<?> stringBuilderType = ctInvocation.getFactory().Type().createReference(java.lang.StringBuilder.class);
        if (!ctInvocation.getType().equals(stringBuilderType)) {
            return;
        }

        if (!ctInvocation.getExecutable().getSimpleName().equals("append")) {
            return;
        }

        // only visit the outermost invocations
        if (ctInvocation.getParent(CtInvocation.class) != null) return;

        List<CtExpression<?>> formatArgs = new ArrayList<>();
        CtExpression<?> invocationExpression = ctInvocation.getTarget();
        CtInvocation<?> currentInvocation = ctInvocation;
        // traverse the chain of append calls
        while (currentInvocation != null) {
            // if one of the calls is not an append call, early exit (e.g. sb.append("a").toString())
            if (!currentInvocation.getExecutable().getSimpleName().equals("append")) {
                return;
            }

            List<CtExpression<?>> arguments = currentInvocation.getArguments();
            // only one argument should be passed to append
            if (arguments.size() != 1) {
                return;
            }

            // append(char[]) appends the characters, while %s would print [C@...
            CtTypeReference<?> argumentType = ExpressionUtil.getExpressionType(arguments.getFirst());
            if (argumentType instanceof CtArrayTypeReference<?> arrayType && TypeUtil.isTypeEqualTo(arrayType.getComponentType(), char.class)) {
                return;
            }

            formatArgs.addAll(arguments);

            if (currentInvocation.getTarget() instanceof CtInvocation<?> ctInvocationTarget) {
                currentInvocation = ctInvocationTarget;
            // the last part of the chain should be an expression of type StringBuilder
            } else if (!stringBuilderType.equals(ExpressionUtil.getExpressionType(currentInvocation.getTarget()))) {
                return;
            } else {
                invocationExpression = currentInvocation.getTarget();
                currentInvocation = null;
            }
        }

        Collections.reverse(formatArgs);

        String target = ExpressionUtil.toReceiverString(invocationExpression);
        this.checkArgs(ctInvocation, formatArgs, suggestion -> "%s.append(%s)".formatted(target, suggestion));
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtExpression<String>>() {
            @Override
            public void process(CtExpression<String> ctExpression) {
                if (ctExpression instanceof CtBinaryOperator<?> ctBinaryOperator) {
                    checkCtBinaryOperator(ctBinaryOperator);
                } else if (ctExpression instanceof CtInvocation<?> ctInvocation) {
                    checkCtInvocation(ctInvocation);
                }
            }
        });
    }

    @Override
    public Optional<Integer> maximumProblems() {
        return Optional.of(1);
    }
}
