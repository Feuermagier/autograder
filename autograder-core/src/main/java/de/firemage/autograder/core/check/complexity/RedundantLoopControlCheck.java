package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.check.structure.DuplicateIfBlock;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtBreak;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtWhile;

import java.util.List;
import java.util.Map;

@ExecutableCheck(reportedProblems = { ProblemType.REDUNDANT_LOOP_CONTROL })
public class RedundantLoopControlCheck extends IntegratedCheck {
    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtWhile>() {
            @Override
            public void process(CtWhile ctWhile) {
                if (!ExpressionUtil.tryGetBooleanLiteral(ctWhile.getLoopingExpression()).orElse(false)) {
                    return;
                }

                List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctWhile.getBody());
                if (statements.isEmpty() || !(statements.getFirst() instanceof CtIf ctIf) || ctIf.getElseStatement() != null) {
                    return;
                }

                // a labeled break could target an outer loop
                if (!(StatementUtil.unwrapStatement(ctIf.getThenStatement()) instanceof CtBreak ctBreak)
                    || ctBreak.getTargetLabel() != null) {
                    return;
                }

                CtExpression<Boolean> suggestion = ExpressionUtil.negate(ctIf.getCondition());
                if (ExpressionUtil.countBooleanOperators(suggestion) > DuplicateIfBlock.MAX_BOOLEAN_OPERATORS) {
                    return;
                }

                addLocalProblem(
                    ctIf,
                    new LocalizedMessage(
                        "common-reimplementation",
                        Map.of("suggestion", "while (%s) { ... }".formatted(suggestion))
                    ),
                    ProblemType.REDUNDANT_LOOP_CONTROL
                );
            }
        });
    }
}
