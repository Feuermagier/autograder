package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.ForLoopRange;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFor;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.visitor.filter.VariableAccessFilter;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@ExecutableCheck(reportedProblems = { ProblemType.COLLECTIONS_N_COPIES })
public class CollectionsNCopies extends IntegratedCheck {
    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtFor>() {
            @Override
            public void process(CtFor ctFor) {
                if (ctFor.isImplicit() || !ctFor.getPosition().isValidPosition()) {
                    return;
                }

                ForLoopRange forLoopRange = ForLoopRange.fromCtFor(ctFor).orElse(null);

                List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctFor.getBody());

                if (statements.size() != 1
                    || forLoopRange == null
                    || !(statements.get(0) instanceof CtInvocation<?> ctInvocation)
                    || !(ctInvocation.getExecutable().getSimpleName().equals("add"))
                    || ctInvocation.getArguments().size() != 1
                    || !(ctInvocation.getTarget() instanceof CtVariableRead<?> ctVariableRead)
                    || !TypeUtil.isSubtypeOf(ExpressionUtil.getExpressionType(ctVariableRead), java.util.Collection.class)
                    // a set only needs one add, so the suggestion would not help
                    || TypeUtil.isSubtypeOf(ExpressionUtil.getExpressionType(ctVariableRead), java.util.Set.class)) {
                    return;
                }

                // return if the for loop uses the loop variable (would not be a simple repetition)
                if (!ctFor.getBody().getElements(new VariableAccessFilter<>(forLoopRange.loopVariable())).isEmpty()) {
                    return;
                }

                CtExpression<?> rhs = ctInvocation.getArguments().get(0);
                if (!TypeUtil.isImmutable(rhs.getType()) || !ExpressionUtil.isSideEffectFree(rhs)) {
                    return;
                }

                // the loop changes the collection, so the value and the bound must not depend on it:
                // list.add(list.size()) or i < 10 - list.size()
                // the start of the loop is only evaluated once, so it may use the collection
                if (Stream.of(rhs, forLoopRange.end()).anyMatch(ctExpression ->
                    !ctExpression.getElements(new VariableAccessFilter<>(ctVariableRead.getVariable())).isEmpty())) {
                    return;
                }

                // a cast applies to the whole call without parentheses: (List<Integer>) values.addAll(...)
                String collection = ctVariableRead.getTypeCasts().isEmpty()
                    ? ctVariableRead.toString()
                    : "(%s)".formatted(ctVariableRead);

                addLocalProblem(
                    ctFor,
                    new LocalizedMessage(
                        "common-reimplementation",
                        Map.of("suggestion", "%s.addAll(Collections.nCopies(%s, %s))".formatted(
                            collection,
                            forLoopRange.length(),
                            rhs
                        ))
                    ),
                    ProblemType.COLLECTIONS_N_COPIES
                );
            }
        });
    }
}
