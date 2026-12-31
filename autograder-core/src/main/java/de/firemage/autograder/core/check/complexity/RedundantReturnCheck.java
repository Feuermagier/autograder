package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CaseKind;
import spoon.reflect.code.CtCase;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtStatementList;
import spoon.reflect.code.CtSwitch;
import spoon.reflect.code.CtSynchronized;
import spoon.reflect.code.CtTry;
import spoon.reflect.declaration.CtExecutable;

import java.util.List;

@ExecutableCheck(reportedProblems = { ProblemType.REDUNDANT_VOID_RETURN })
public class RedundantReturnCheck extends IntegratedCheck {
    // Follows all paths to the statements that are executed last and reports them if they are a return without a value.
    private void checkLastStatement(CtStatement ctStatement) {
        switch (ctStatement) {
            case CtReturn<?> ctReturn -> this.checkReturn(ctReturn);
            // this is a block or the case of a switch
            case CtStatementList _ -> {
                List<CtStatement> statements = StatementUtil.getEffectiveStatements(ctStatement);
                if (!statements.isEmpty()) {
                    this.checkLastStatement(statements.getLast());
                }
            }
            case CtIf ctIf -> {
                this.checkLastStatement(ctIf.getThenStatement());
                this.checkLastStatement(ctIf.getElseStatement());
            }
            case CtSwitch<?> ctSwitch -> {
                for (CtCase<?> ctCase : ctSwitch.getCases()) {
                    // without an arrow, the code would continue with the next case
                    if (ctCase.getCaseKind() == CaseKind.ARROW || ctCase == ctSwitch.getCases().getLast()) {
                        this.checkLastStatement(ctCase);
                    }
                }
            }
            case CtTry ctTry -> {
                // the finally block is ignored, because a return in it discards exceptions (JLS §14.20.2)
                this.checkLastStatement(ctTry.getBody());
                for (CtCatch ctCatch : ctTry.getCatchers()) {
                    this.checkLastStatement(ctCatch.getBody());
                }
            }
            case CtSynchronized ctSynchronized -> this.checkLastStatement(ctSynchronized.getBlock());
            // loops are ignored, because a return in them prevents the next iteration
            case null, default -> {}
        }
    }

    private void checkReturn(CtReturn<?> ctReturn) {
        if (ctReturn.isImplicit()
            || !ctReturn.getPosition().isValidPosition()
            || ctReturn.getReturnedExpression() != null) {
            return;
        }

        this.addLocalProblem(
            ctReturn,
            new LocalizedMessage("redundant-return"),
            ProblemType.REDUNDANT_VOID_RETURN
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtExecutable<?>>() {
            @Override
            public void process(CtExecutable<?> ctExecutable) {
                if (ctExecutable.isImplicit() || !ctExecutable.getPosition().isValidPosition()) {
                    return;
                }

                checkLastStatement(ctExecutable.getBody());
            }
        });
    }
}
