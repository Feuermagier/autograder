package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.check.structure.DuplicateIfBlock;
import de.firemage.autograder.core.integrated.ExpressionUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StatementUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.effects.AssignmentEffect;
import de.firemage.autograder.core.integrated.effects.Effect;
import de.firemage.autograder.core.integrated.evaluator.Evaluator;
import de.firemage.autograder.core.integrated.evaluator.algebra.ApplyAbsorptionLaw;
import de.firemage.autograder.core.integrated.evaluator.algebra.ApplyShortCircuit;
import de.firemage.autograder.core.integrated.evaluator.fold.EvaluateLiteralOperations;
import de.firemage.autograder.core.integrated.evaluator.fold.EvaluatePartialLiteralOperations;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtAssignment;
import spoon.reflect.code.CtBlock;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtOperatorAssignment;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.declaration.CtMethod;

import java.util.List;
import java.util.Map;
import java.util.Set;

@ExecutableCheck(reportedProblems = { ProblemType.REDUNDANT_IF_FOR_BOOLEAN })
public class RedundantIfForBooleanCheck extends IntegratedCheck {
    private static final Set<String> METHODS_TO_IGNORE = Set.of("equals", "hashCode");

    private String makeSuggestion(CtExpression<?> ctExpression, Effect thenEffect, Effect elseEffect) {
        if (thenEffect instanceof AssignmentEffect thenAssignment && elseEffect instanceof AssignmentEffect) {
            return "%s = %s".formatted(
                thenAssignment.target(),
                ctExpression
            );
        }

        // otherwise it is a return statement
        return "return %s".formatted(ctExpression);
    }

    private void checkIfElse(CtIf ifStatement, CtStatement thenStmt, CtStatement elseStmt) {
        Effect thenEffect = StatementUtil.tryMakeEffect(thenStmt).orElse(null);
        Effect elseEffect = StatementUtil.tryMakeEffect(elseStmt).orElse(null);

        // skip if they are not both return statements or both assignments to the same variable
        if (thenEffect == null
            || elseEffect == null
            || !thenEffect.isSameEffect(elseEffect)
            // a &= b depends on the old value, so it is not a plain assignment
            || thenStmt instanceof CtOperatorAssignment<?, ?>
            || elseStmt instanceof CtOperatorAssignment<?, ?>
            || !(thenStmt instanceof CtReturn<?>) && !(thenStmt instanceof CtAssignment<?, ?>)
            || thenEffect.value().isEmpty()
            || elseEffect.value().isEmpty()) {
            return;
        }

        CtExpression<?> thenValue = thenEffect.value().get();
        CtExpression<?> elseValue = elseEffect.value().get();

        // skip if they do not assign or return a boolean expression
        if (!ExpressionUtil.isBoolean(thenValue) || !ExpressionUtil.isBoolean(elseValue)) {
            return;
        }

        // skip duplicate values that are identical, because this would conflict with the DuplicateIfBlockCheck
        if (thenValue.equals(elseValue)) {
            return;
        }

        // skip if one of the values is not a literal, a guard clause is easier to read than a combined condition
        if (!(thenValue instanceof CtLiteral<?> thenLiteral) || !(elseValue instanceof CtLiteral<?>)) {
            return;
        }

        // the two values are different literals, so the suggestion is the condition or its negation
        Evaluator evaluator = new Evaluator(
            ApplyShortCircuit.create(),
            EvaluateLiteralOperations.create(),
            EvaluatePartialLiteralOperations.create(),
            ApplyAbsorptionLaw.create()
        );
        CtExpression<Boolean> condition = ifStatement.getCondition();
        CtExpression<?> suggestion = evaluator.evaluate(Boolean.TRUE.equals(thenLiteral.getValue())
            ? condition
            : ExpressionUtil.negate(condition));

        if (ExpressionUtil.countBooleanOperators(suggestion) > DuplicateIfBlock.MAX_BOOLEAN_OPERATORS) {
            return;
        }

        addLocalProblem(
            condition,
            new LocalizedMessage(
                "common-reimplementation",
                Map.of(
                    "suggestion", makeSuggestion(suggestion, thenEffect, elseEffect)
                )
            ),
            ProblemType.REDUNDANT_IF_FOR_BOOLEAN
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtBlock<?>>() {
            @Override
            public void process(CtBlock<?> block) {
                CtMethod<?> parentMethod = block.getParent(CtMethod.class);
                if (parentMethod != null && METHODS_TO_IGNORE.contains(parentMethod.getSimpleName())) {
                    return;
                }

                List<CtStatement> statements = StatementUtil.getEffectiveStatements(block);

                for (int i = 0; i < statements.size(); i++) {
                    CtStatement statement = statements.get(i);

                    if (!(statement instanceof CtIf ifStmt) || ifStmt.getThenStatement() == null) {
                        continue;
                    }

                    CtStatement thenStatement = StatementUtil.unwrapStatement(ifStmt.getThenStatement());
                    CtStatement elseStatement = ifStmt.getElseStatement();

                    // if(...) { return true } return false
                    // only a return can replace the else, because a following assignment would also run after the then branch
                    if (elseStatement == null
                        && i + 1 < statements.size()
                        && statements.get(i + 1) instanceof CtReturn<?>) {
                        elseStatement = statements.get(i + 1);
                    }

                    if (elseStatement == null) {
                        continue;
                    }

                    checkIfElse(
                        ifStmt,
                        thenStatement,
                        StatementUtil.unwrapStatement(elseStatement)
                    );
                }
            }
        });
    }
}
