package de.firemage.autograder.core.check.api;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.declaration.CtElement;

import java.util.Hashtable;
import java.util.Map;
import java.util.Stack;
import java.util.Vector;

@ExecutableCheck(reportedProblems = {ProblemType.DEPRECATED_COLLECTION_USED})
public class OldCollectionCheck extends IntegratedCheck {
    private void reportProblem(CtElement ctElement, String original, String suggestion) {
        this.addLocalProblem(
            ctElement,
            new LocalizedMessage("suggest-replacement", Map.of("original", original, "suggestion", suggestion)),
            ProblemType.DEPRECATED_COLLECTION_USED
        );
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtConstructorCall<?>>() {
            @Override
            public void process(CtConstructorCall ctConstructorCall) {
                if (TypeUtil.isTypeEqualTo(ctConstructorCall.getType(), Vector.class)) {
                    reportProblem(ctConstructorCall, "Vector", "ArrayList");
                } else if (TypeUtil.isTypeEqualTo(ctConstructorCall.getType(), Hashtable.class)) {
                    reportProblem(ctConstructorCall, "Hashtable", "HashMap");
                } else if (TypeUtil.isTypeEqualTo(ctConstructorCall.getType(), Stack.class)) {
                    reportProblem(ctConstructorCall, "Stack", "Deque");
                }
            }
        });
    }
}
