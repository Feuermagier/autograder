package de.firemage.autograder.core.check.oop;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import de.firemage.autograder.core.integrated.UsesFinder;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.code.CtLoop;
import spoon.reflect.code.CtNewArray;
import spoon.reflect.code.CtThisAccess;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.reflect.reference.CtTypeReference;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@ExecutableCheck(reportedProblems = { ProblemType.PARAMETER_SHOULD_BE_ATTRIBUTE })
public class ParameterShouldBeAttribute extends IntegratedCheck {
    private static final int MINIMUM_METHOD_COUNT = 4;

    private record ParameterKey(String name, CtTypeReference<?> type) {}

    private static boolean isPossibleAttribute(CtTypeReference<?> type) {
        // a one dimensional array holds a list of values, a two dimensional array like char[][] can be a board
        boolean isOneDimensionalArray = type instanceof CtArrayTypeReference<?> arrayType
            && !(arrayType.getComponentType() instanceof CtArrayTypeReference<?>);

        // a text is built again in each call, so the builder does not belong to the object
        return !isOneDimensionalArray
            && !TypeUtil.isImmutable(type)
            && !TypeUtil.isTypeEqualTo(type, StringBuilder.class, StringBuffer.class);
    }

    // The parameter of a method can only be read inside of this method, so a read
    // of a parameter of the group is a call that passes it on.
    //
    //     void handlePick(Game game) { handleDiscard(game); }
    private static boolean isPassedOn(CtExpression<?> argument, List<? extends CtParameter<?>> group) {
        return argument instanceof CtVariableRead<?> read
            && read.getVariable().getDeclaration() instanceof CtParameter<?> passed
            && group.stream().anyMatch(member -> member == passed);
    }

    // A field, or a local that is created once and never assigned again.
    private static boolean isSharedObject(CtVariable<?> variable) {
        return switch (variable) {
            case CtField<?> _ -> true;
            case CtLocalVariable<?> ctLocalVariable -> isCreatedOnce(ctLocalVariable);
            default -> false;
        };
    }

    private static boolean isCreatedOnce(CtLocalVariable<?> ctLocalVariable) {
        CtExpression<?> initialValue = ctLocalVariable.getDefaultExpression();
        boolean isNewObject = initialValue instanceof CtConstructorCall<?> || initialValue instanceof CtNewArray<?>;

        // a variable in a loop gets a new object in each iteration
        return isNewObject
            && ctLocalVariable.getParent(CtLoop.class) == null
            && UsesFinder.variableWrites(ctLocalVariable).hasNone();
    }

    // Returns the variable that the argument reads, or null if it is not a shared object.
    private static CtVariable<?> getSharedVariable(CtExpression<?> argument) {
        if (!(argument instanceof CtVariableRead<?> read)) {
            return null;
        }

        // red.board and blue.board both read the field "board", so only fields of this or of a type count
        if (read instanceof CtFieldRead<?> fieldRead
            && !(fieldRead.getTarget() instanceof CtThisAccess<?> || fieldRead.getTarget() instanceof CtTypeAccess<?>)) {
            return null;
        }

        CtVariable<?> variable = read.getVariable().getDeclaration();
        return variable != null && isSharedObject(variable) ? variable : null;
    }

    private static CtMethod<?> getMethod(CtParameter<?> ctParameter) {
        return ctParameter.getParent(CtMethod.class);
    }

    // The values that the calls pass to the parameter.
    private static Stream<CtExpression<?>> streamArguments(CtParameter<?> ctParameter) {
        int position = getMethod(ctParameter).getParameters().indexOf(ctParameter);

        return UsesFinder.executableUses(getMethod(ctParameter))
            .ofType(CtInvocation.class)
            .map(invocation -> (CtExpression<?>) invocation.getArguments().get(position));
    }

    private static boolean isSameObjectInAllCalls(CtType<?> ctType, List<? extends CtParameter<?>> group) {
        // a method reference passes its arguments on without a call here
        boolean hasOnlyCalls = group.stream()
            .allMatch(ctParameter -> UsesFinder.executableUses(getMethod(ctParameter)).allMatch(CtInvocation.class::isInstance));
        List<CtExpression<?>> arguments = group.stream()
            .flatMap(ParameterShouldBeAttribute::streamArguments)
            .filter(argument -> !isPassedOn(argument, group))
            .toList();
        if (!hasOnlyCalls || arguments.isEmpty()) {
            return false;
        }

        CtVariable<?> source = getSharedVariable(arguments.getFirst());
        if (source == null || arguments.stream().anyMatch(argument -> getSharedVariable(argument) != source)) {
            return false;
        }

        // static methods that are called from another class are a helper class, the parameter is meant as an argument
        long externalCallCount = arguments.stream()
            .filter(argument -> argument.getParent(CtType.class) != ctType)
            .count();
        boolean isStaticHelper = externalCallCount > 1
            && group.stream().allMatch(ctParameter -> getMethod(ctParameter).isStatic());

        return !isStaticHelper;
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtType<?>>() {
            @Override
            public void process(CtType<?> ctType) {
                // varargs are left out, a call can pass a different number of arguments to them
                Map<ParameterKey, List<CtParameter<?>>> groups = ctType.getMethods().stream()
                    .filter(ctMethod -> !MethodUtil.isOverridingMethod(ctMethod))
                    .flatMap(ctMethod -> ctMethod.getParameters().stream())
                    .filter(ctParameter -> !ctParameter.isVarArgs() && isPossibleAttribute(ctParameter.getType()))
                    .collect(Collectors.groupingBy(
                        ctParameter -> new ParameterKey(ctParameter.getSimpleName(), ctParameter.getType()),
                        LinkedHashMap::new,
                        Collectors.toList()
                    ));

                for (List<CtParameter<?>> group : groups.values()) {
                    if (group.size() >= MINIMUM_METHOD_COUNT && isSameObjectInAllCalls(ctType, group)) {
                        CtParameter<?> first = group.stream()
                            .min(Comparator.comparingInt((CtParameter<?> ctParameter) -> ctParameter.getPosition().getSourceStart()))
                            .orElseThrow();

                        addLocalProblem(
                            first,
                            new LocalizedMessage(
                                "parameter-should-be-attribute",
                                Map.of(
                                    "name", first.getSimpleName(),
                                    "count", group.size()
                                )
                            ),
                            ProblemType.PARAMETER_SHOULD_BE_ATTRIBUTE
                        );
                    }
                }
            }
        });
    }
}
