package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtAssignment;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtExecutableReferenceExpression;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.code.CtNewClass;
import spoon.reflect.code.CtReturn;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtTypeReference;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@ExecutableCheck(reportedProblems = { ProblemType.UNUSED_DIAMOND_OPERATOR })
public class DiamondOperatorCheck extends IntegratedCheck {
    // All of these are assignment contexts (JLS §5.2), only there (and for arguments) the expected type is used (JLS §15.9)
    private static Optional<CtTypeReference<?>> getExpectedType(CtConstructorCall<?> ctConstructorCall) {
        // This attempts to obtain the expected type for a constructor call from the context.
        //
        // This expected type is then later used to decide whether type arguments like
        // `<A, B>` are necessary or not.
        //
        // This is rather complicated to handle perfectly. The previous version used PMD which seems to build
        // its own type inference system. Using javac or JDT has been considered too, but both have issues
        // where they produce false-positives. javac was the most promising one, but it depends on the JDK
        // that is installed, making it hard to track issues, given that the check would depend on the user JDK.
        //
        // The below is a best-effort of the common case found in submissions, if the expression occurs in an
        // unhandled case, it will simply be ignored, resulting in a false-negative.
        return switch (ctConstructorCall.getParent()) {
            // for var there is no expected type
            case CtLocalVariable<?> ctLocalVariable when ctLocalVariable.isInferred() -> Optional.empty();
            case CtVariable<?> ctVariable -> Optional.ofNullable(ctVariable.getType());
            case CtAssignment<?, ?> ctAssignment when ctAssignment.getAssignment() == ctConstructorCall ->
                Optional.ofNullable(ctAssignment.getAssigned().getType());
            // the executable might be a lambda, for which the return type is not written in the code
            case CtReturn<?> ctReturn when ctReturn.getParent(CtExecutable.class) instanceof CtMethod<?> ctMethod ->
                Optional.ofNullable(ctMethod.getType());
            default -> Optional.empty();
        };
    }

    // With a diamond, every non-private method of an anonymous class must override a method (JLS §15.9.5)
    private static boolean isDiamondAllowed(CtConstructorCall<?> ctConstructorCall) {
        return !(ctConstructorCall instanceof CtNewClass<?> ctNewClass)
            || ctNewClass.getAnonymousClass()
                .getMethods()
                .stream()
                .allMatch(ctMethod -> ctMethod.isPrivate() || MethodUtil.isOverridingMethod(ctMethod));
    }

    // With a diamond, the arguments might select a different constructor (JLS §15.9.3). For example with a `SortedSet<Integer>`,
    // `new TreeSet<Number>(set)` calls `TreeSet(Collection<? extends E>)`, but `new TreeSet<>(set)` calls `TreeSet(SortedSet<E>)`,
    // which does not compile if a `Set<Number>` is expected.
    //
    // Finding the constructor would require overload resolution, so all arguments with other type arguments (or raw types)
    // are considered to be a problem.
    private static boolean mightSelectOtherConstructor(CtConstructorCall<?> ctConstructorCall) {
        List<CtTypeReference<?>> typeArguments = ctConstructorCall.getType().getActualTypeArguments();

        return ctConstructorCall.getArguments()
            .stream()
            // the type of a lambda depends on the constructor and not the other way around
            .filter(argument -> !(argument instanceof CtLambda<?> || argument instanceof CtExecutableReferenceExpression<?, ?>))
            .map(ExpressionUtil::getExpressionType)
            .anyMatch(type -> type.getTypeDeclaration() != null
                && !type.getTypeDeclaration().getFormalCtTypeParameters().isEmpty()
                && !type.getActualTypeArguments().equals(typeArguments));
    }

    private static boolean hasRedundantTypeArguments(CtConstructorCall<?> ctConstructorCall) {
        CtTypeReference<?> type = ctConstructorCall.getType();
        List<CtTypeReference<?>> typeArguments = type.getActualTypeArguments();
        if (typeArguments.isEmpty()
            // the diamond operator is already used
            || typeArguments.stream().anyMatch(CtElement::isImplicit)
            // in `new <A>Example<B>()` the diamond is not allowed (JLS §15.9)
            || !ctConstructorCall.getActualTypeArguments().isEmpty()
            // a cast is not an assignment context, so the expected type would not be used (JLS §15.9)
            || !ctConstructorCall.getTypeCasts().isEmpty()) {
            return false;
        }

        CtTypeReference<?> expectedType = getExpectedType(ctConstructorCall).orElse(null);
        return expectedType != null
            && expectedType.getActualTypeArguments().equals(typeArguments)
            // otherwise the type parameters could not be inferred from the expected type
            && TypeUtil.hasSameTypeParameters(type, expectedType)
            && isDiamondAllowed(ctConstructorCall)
            && !mightSelectOtherConstructor(ctConstructorCall);
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtConstructorCall<?>>() {
            @Override
            public void process(CtConstructorCall<?> ctConstructorCall) {
                if (ctConstructorCall.isImplicit()
                    || !ctConstructorCall.getPosition().isValidPosition()
                    || !hasRedundantTypeArguments(ctConstructorCall)) {
                    return;
                }

                String typeArguments = ctConstructorCall.getType()
                    .getActualTypeArguments()
                    .stream()
                    .map(CtTypeReference::toString)
                    .collect(Collectors.joining(", ", "<", ">"));

                addLocalProblem(
                    ctConstructorCall,
                    new LocalizedMessage("use-diamond-operator", Map.of("type", typeArguments)),
                    ProblemType.UNUSED_DIAMOND_OPERATOR
                );
            }
        });
    }

    @Override
    public Optional<Integer> maximumProblems() {
        return Optional.of(3);
    }
}
