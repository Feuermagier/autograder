package de.firemage.autograder.core.check.debug;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.TypeUtil;
import spoon.processing.AbstractProcessor;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtVariableRead;
import spoon.reflect.reference.CtExecutableReference;

import java.io.PrintStream;
import java.io.PrintWriter;

@ExecutableCheck(reportedProblems = {ProblemType.EXCEPTION_PRINT_STACK_TRACE})
public class PrintStackTraceCheck extends IntegratedCheck {
    // Throwable has three overloads, all of them print the stack trace
    private static boolean isPrintStackTrace(CtExecutableReference<?> ctExecutableReference) {
        return MethodUtil.isSignatureEqualTo(ctExecutableReference, void.class, "printStackTrace")
            || MethodUtil.isSignatureEqualTo(ctExecutableReference, void.class, "printStackTrace", PrintStream.class)
            || MethodUtil.isSignatureEqualTo(ctExecutableReference, void.class, "printStackTrace", PrintWriter.class);
    }

    private static boolean hasInvokedPrintStackTrace(CtInvocation<?> ctInvocation) {
        return ctInvocation.getTarget() instanceof CtVariableRead<?> ctVariableRead
            // workaround for https://github.com/INRIA/spoon/issues/5414
            && ctVariableRead.getType().getTypeDeclaration() != null
            // ensure the method is called on the correct type
            && TypeUtil.isSubtypeOf(ctVariableRead.getType(), java.lang.Throwable.class)
            && isPrintStackTrace(ctInvocation.getExecutable());
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.processWith(new AbstractProcessor<CtInvocation<?>>() {
            @Override
            public void process(CtInvocation<?> ctInvocation) {
                if (hasInvokedPrintStackTrace(ctInvocation)) {
                    addLocalProblem(
                        ctInvocation,
                        new LocalizedMessage("print-stack-trace"),
                        ProblemType.EXCEPTION_PRINT_STACK_TRACE
                    );
                }
            }
        });
    }
}
