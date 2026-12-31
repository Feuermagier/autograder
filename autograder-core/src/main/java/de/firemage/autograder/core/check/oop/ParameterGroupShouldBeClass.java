package de.firemage.autograder.core.check.oop;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.CoreUtil;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ExecutableCheck(reportedProblems = { ProblemType.PARAMETER_GROUP_SHOULD_BE_CLASS })
public class ParameterGroupShouldBeClass extends IntegratedCheck {
    // with only two methods or two parameters, the same parameters are more likely a coincidence
    private static final int MIN_PARAMETERS = 3;
    private static final int MIN_METHOD_NAMES = 3;

    private record Group(Set<ParameterKey> parameters, List<CtMethod<?>> methods) {
        List<String> methodNames() {
            return methods.stream()
                .map(CtMethod::getSimpleName)
                .distinct()
                .toList();
        }
    }

    private static Set<ParameterKey> getImmutableParameters(CtExecutable<?> ctMethod) {
        return ctMethod.getParameters().stream()
            .filter(ctParameter -> TypeUtil.isImmutable(ctParameter.getType()))
            .map(ParameterKey::of)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    // A group like {a, b, c} can be the intersection of three methods, so every intersection is a candidate.
    private static Set<Set<ParameterKey>> findCandidates(List<? extends CtMethod<?>> methods) {
        Set<Set<ParameterKey>> candidates = new LinkedHashSet<>();
        for (CtMethod<?> ctMethod : methods) {
            Set<ParameterKey> parameters = getImmutableParameters(ctMethod);
            List<Set<ParameterKey>> shared = candidates.stream()
                .map(candidate -> CoreUtil.intersection(candidate, parameters))
                .filter(candidate -> candidate.size() >= MIN_PARAMETERS)
                .toList();
            candidates.add(parameters);
            candidates.addAll(shared);
        }
        return candidates;
    }

    // the group with the most methods first, then the one with more parameters
    private static Optional<Group> findLargestGroup(
        Set<? extends Set<ParameterKey>> candidates,
        List<CtMethod<?>> methods
    ) {
        return candidates.stream()
            .map(candidate -> new Group(
                candidate,
                methods.stream()
                    .filter(ctMethod -> getImmutableParameters(ctMethod).containsAll(candidate))
                    .toList()
            ))
            .filter(group -> group.methodNames().size() >= MIN_METHOD_NAMES)
            .max(Comparator.comparingInt((Group group) -> group.methods().size())
                .thenComparingInt(group -> group.parameters().size()));
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        List<CtMethod<?>> methods = new ArrayList<>();
        staticAnalysis.processWith(new AbstractProcessor<CtMethod<?>>() {
            @Override
            public void process(CtMethod<?> ctMethod) {
                if (!MethodUtil.isOverridingMethod(ctMethod)
                    && getImmutableParameters(ctMethod).size() >= MIN_PARAMETERS) {
                    methods.add(ctMethod);
                }
            }
        });
        methods.sort(ElementUtil.SOURCE_ORDER);

        Set<Set<ParameterKey>> candidates = findCandidates(methods);

        // each method is reported in at most one group
        Optional<Group> largest = findLargestGroup(candidates, methods);
        while (largest.isPresent()) {
            Group group = largest.get();
            CtMethod<?> first = group.methods().getFirst();

            // the first method contains all parameters of the group, in its own order
            String parameterNames = getImmutableParameters(first).stream()
                .filter(group.parameters()::contains)
                .map(ParameterKey::name)
                .collect(Collectors.joining(", "));

            this.addLocalProblem(
                first,
                new LocalizedMessage(
                    "parameter-group-should-be-class",
                    Map.of(
                        "parameters", parameterNames,
                        "methods", String.join(", ", group.methodNames())
                    )
                ),
                ProblemType.PARAMETER_GROUP_SHOULD_BE_CLASS
            );

            methods.removeAll(group.methods());
            largest = findLargestGroup(candidates, methods);
        }
    }
}
