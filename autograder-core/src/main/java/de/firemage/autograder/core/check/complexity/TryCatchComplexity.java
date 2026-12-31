package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StatementUtil;
import spoon.reflect.code.CtBlock;
import spoon.reflect.code.CtCase;
import spoon.reflect.code.CtDo;
import spoon.reflect.code.CtFor;
import spoon.reflect.code.CtForEach;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtWhile;
import spoon.reflect.visitor.CtScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The TryCatchComplexity check checks that the number of statements in a try-catch block
 * is not too high. (lower than {@link TryCatchComplexity#MAX_ALLOWED_STATEMENTS}). Note that this check does not count
 * every statement. Blocks are not counted as statements for example:
 * {@code
 *  {
 *      int a = 0;
 *      int b = 0;
 *  }
 * }
 * Counts as two statements. The for loop counts as one statement as well as the if statement, switch, for-each, while,
 * do-while etc.
 * Nested statements are counted as well (ignoring nested statements of method invocations).
 */
@ExecutableCheck(reportedProblems = {ProblemType.TRY_CATCH_COMPLEXITY})
public class TryCatchComplexity extends IntegratedCheck {
    public static final int MAX_ALLOWED_STATEMENTS = 15;
    public static final String LOCALIZED_MESSAGE_KEY = "try-catch-complexity";

    @Override
    public void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.getModel().getRootPackage().accept(new CtScanner() {
                @Override
                public void visitCtTry(CtTry ctTry) {
                    List<CtStatement> statements = new ArrayList<>();
                    visitStatements(StatementUtil.getEffectiveStatements(ctTry.getBody()), statements);
                    if (statements.size() > MAX_ALLOWED_STATEMENTS) {
                        addLocalProblem(ctTry,
                                new LocalizedMessage(LOCALIZED_MESSAGE_KEY, Map.of("max", MAX_ALLOWED_STATEMENTS)),
                                ProblemType.TRY_CATCH_COMPLEXITY
                        );
                    }
                }
            });
    }
    private void visitStatements(List<? extends CtStatement> statements, List<CtStatement> allStatements) {
        // Method invocations count as one statement, their nested statements are not counted.
        for (CtStatement statement : statements) {
            if (MethodUtil.isInvocation(statement)) {
                allStatements.add(statement);
            } else {
                visitStatement(statement, allStatements);
            }
        }
    }

    private void visitStatement(CtStatement statement, List<CtStatement> allStatements) {
        // The CtStatement may be null if the body of an if statement is empty. for example "if (true);"
        if (statement == null || allStatements.size() > MAX_ALLOWED_STATEMENTS) {
            return;
        }
        // avoid adding blocks to the list of allStatements
        if (!(statement instanceof CtBlock)) {
            allStatements.add(statement);
        }
        statement.accept(new CtScanner() {
            @Override
            public void visitCtTry(CtTry ctTry) {
                visitStatements(StatementUtil.getEffectiveStatements(ctTry.getBody()), allStatements);
                ctTry.getCatchers().forEach(catcher ->
                        visitStatements(StatementUtil.getEffectiveStatements(catcher.getBody()), allStatements));
            }
            @Override
            public void visitCtIf(CtIf ctIf) {
                visitStatement(ctIf.getThenStatement(), allStatements);
                visitStatement(ctIf.getElseStatement(), allStatements);
            }
            @Override
            public <R> void visitCtBlock(CtBlock<R> block) {
                visitStatements(StatementUtil.getEffectiveStatements(block), allStatements);
            }
            @Override
            public void visitCtDo(CtDo doLoop) {
                visitStatement(doLoop.getBody(), allStatements);
            }
            @Override
            public <S> void visitCtCase(CtCase<S> ctCase) {
                allStatements.add(ctCase);
                visitStatements(StatementUtil.getEffectiveStatements(ctCase), allStatements);
            }
            @Override
            public void visitCtFor(CtFor forLoop) {
                visitStatement(forLoop.getBody(), allStatements);
            }
            @Override
            public void visitCtForEach(CtForEach foreach) {
                visitStatement(foreach.getBody(), allStatements);
            }
            @Override
            public void visitCtWhile(CtWhile whileLoop) {
                visitStatement(whileLoop.getBody(), allStatements);
            }
            @Override
            public <T> void visitCtLambda(CtLambda<T> lambda) {
                allStatements.add(lambda.getBody());
            }
        });
    }
}
