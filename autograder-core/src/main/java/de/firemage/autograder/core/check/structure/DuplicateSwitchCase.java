package de.firemage.autograder.core.check.structure;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.structure.StructuralEqualsVisitor;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CaseKind;
import spoon.reflect.code.CtAbstractSwitch;
import spoon.reflect.code.CtBreak;
import spoon.reflect.code.CtCFlowBreak;
import spoon.reflect.code.CtCase;
import spoon.reflect.code.CtCasePattern;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtStatement;
import spoon.reflect.reference.CtVariableReference;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@ExecutableCheck(reportedProblems = { ProblemType.DUPLICATE_SWITCH_CASE })
public class DuplicateSwitchCase extends IntegratedCheck {
    // each group holds a case with code, preceded by the empty cases whose labels share that code
    private static List<List<CtCase<?>>> listMergeableCases(CtAbstractSwitch<?> ctSwitch) {
        List<List<CtCase<?>>> result = new ArrayList<>();
        List<CtCase<?>> group = new ArrayList<>();
        boolean isFallenInto = false;
        for (CtCase<?> ctCase : ctSwitch.getCases()) {
            group.add(ctCase);
            List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctCase);
            // arrow cases never fall through
            boolean isArrow = ctCase.getCaseKind() == CaseKind.ARROW;
            if (statements.isEmpty() && !isArrow) {
                continue;
            }

            boolean isClosed = isArrow || statements.getLast() instanceof CtCFlowBreak;
            if (!isFallenInto && isClosed && !statements.isEmpty() && !isOnlyBreak(statements) && group.stream().allMatch(DuplicateSwitchCase::hasListableLabels)) {
                result.add(List.copyOf(group));
            }

            group.clear();
            isFallenInto = !isClosed;
        }

        return result;
    }

    // a case with only a break does nothing, like case LEFT: break;
    private static boolean isOnlyBreak(List<CtStatement> statements) {
        return statements.size() == 1 && statements.getFirst() instanceof CtBreak ctBreak && ctBreak.getTargetLabel() == null;
    }

    // default has no expressions, patterns and null can not be listed with other labels
    private static boolean hasListableLabels(CtCase<?> ctCase) {
        return !ctCase.getCaseExpressions().isEmpty()
            && ctCase.getCaseExpressions().stream().noneMatch(expression -> expression instanceof CtCasePattern
                || ExpressionUtil.isNullLiteral(expression));
    }

    private static CtExpression<?> resolveDifferingConstant(Object element) {
        // for two different constants, the references differ and not the expressions around them
        Object expression = element instanceof CtVariableReference<?> ctVariableReference ? ctVariableReference.getParent() : element;
        return expression instanceof CtExpression<?> ctExpression ? ExpressionUtil.resolveConstant(ctExpression) : null;
    }

    private static boolean isSameConstant(StructuralEqualsVisitor.Difference difference) {
        return resolveDifferingConstant(difference.left()) instanceof CtLiteral<?> left
            && resolveDifferingConstant(difference.right()) instanceof CtLiteral<?> right
            && Objects.equals(left.getValue(), right.getValue());
    }

    private static boolean isSameStatements(List<? extends CtStatement> left, List<? extends CtStatement> right) {
        return left.size() == right.size()
            && IntStream.range(0, left.size()).allMatch(index -> StructuralEqualsVisitor.equals(left.get(index), right.get(index), DuplicateSwitchCase::isSameConstant));
    }

    private static String formatLabel(CtExpression<?> label) {
        // enum constants are written without their type in case labels
        return label instanceof CtFieldRead<?> ctFieldRead && label.getType().isEnum()
            ? ctFieldRead.getVariable().getSimpleName()
            : label.toString();
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtAbstractSwitch<?>>() {
            @Override
            public void process(CtAbstractSwitch<?> ctSwitch) {
                if (ctSwitch.isImplicit() || !ctSwitch.getPosition().isValidPosition()) {
                    return;
                }

                List<List<CtCase<?>>> groups = listMergeableCases(ctSwitch);
                while (!groups.isEmpty()) {
                    List<CtCase<?>> group = groups.removeFirst();
                    CtCase<?> caseWithCode = group.getLast();
                    List<CtStatement> statements = StatementUtil.getEffectiveStatements(caseWithCode);
                    List<List<CtCase<?>>> duplicates = groups.stream()
                        .filter(other -> isSameStatements(statements, StatementUtil.getEffectiveStatements(other.getLast())))
                        .toList();
                    if (duplicates.isEmpty()) {
                        continue;
                    }

                    groups.removeAll(duplicates);
                    String labels = Stream.concat(Stream.of(group), duplicates.stream())
                        .flatMap(List::stream)
                        .flatMap(ctCase -> ctCase.getCaseExpressions().stream())
                        .map(DuplicateSwitchCase::formatLabel)
                        .collect(Collectors.joining(", "));

                    addLocalProblem(
                        caseWithCode,
                        new LocalizedMessage("common-reimplementation", Map.of(
                            "suggestion", (caseWithCode.getCaseKind() == CaseKind.ARROW ? "case %s -> ..." : "case %s: ...").formatted(labels)
                        )),
                        ProblemType.DUPLICATE_SWITCH_CASE
                    );
                }
            }
        });
    }
}
