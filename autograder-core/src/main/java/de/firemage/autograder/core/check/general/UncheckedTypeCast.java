package de.firemage.autograder.core.check.general;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.compiler.CompilationDiagnostic;
import de.firemage.autograder.core.compiler.CompilationResult;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;

import java.util.List;

@ExecutableCheck(reportedProblems = { ProblemType.UNCHECKED_TYPE_CAST })
public class UncheckedTypeCast extends IntegratedCheck {
    // The compiler uses the same code for unchecked casts and unchecked conversions
    private static final String WARNING_CODE = "compiler.warn.prob.found.req";
    private static final String UNCHECKED_CAST = "unchecked cast";

    // For `List<String> list = new ArrayList();` the compiler warns about an unchecked conversion. There is no cast in
    // the code, the problem is the raw type, which is already reported by DoNotUseRawTypes.
    //
    // The only difference between the two is the message, which does not depend on the language of the user.
    private static boolean isUncheckedCast(CompilationDiagnostic diagnostic) {
        return diagnostic.code().equals(WARNING_CODE) && diagnostic.message().contains(UNCHECKED_CAST);
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        CompilationResult result = staticAnalysis.getCompilationResult();
        List<CompilationDiagnostic> diagnostics = result.diagnostics()
              .stream()
              .filter(UncheckedTypeCast::isUncheckedCast)
              .toList();

        for (CompilationDiagnostic diagnostic : diagnostics) {
            addLocalProblem(
                diagnostic.codePosition(),
                new LocalizedMessage("unchecked-type-cast"),
                ProblemType.UNCHECKED_TYPE_CAST
            );
        }
    }
}
