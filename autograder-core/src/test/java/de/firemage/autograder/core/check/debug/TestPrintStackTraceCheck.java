package de.firemage.autograder.core.check.debug;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestPrintStackTraceCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.EXCEPTION_PRINT_STACK_TRACE);

    private void assertPrintStackTrace(Problem problem, int line) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("print-stack-trace")),
            this.linter.translateMessage(problem.getExplanation())
        );
        assertEquals(line, problem.getPosition().startLine());
    }

    @Test
    void testPrintStackTrace() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.io.PrintWriter;

                public class Test {
                    public static void main(String[] args) {
                        try {
                            throw new Exception();
                        } catch (Exception exception) {
                            exception.printStackTrace();
                            exception.printStackTrace(System.err);
                            exception.printStackTrace(new PrintWriter(System.err));
                            System.out.println(exception);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertPrintStackTrace(problems.next(), 8);
        assertPrintStackTrace(problems.next(), 9);
        assertPrintStackTrace(problems.next(), 10);
        problems.assertExhausted();
    }

    @Test
    void testOwnOverload() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test extends Exception {
                    void printStackTrace(String prefix) {
                        System.out.println(prefix + getMessage());
                    }

                    static void report(Test exception) {
                        exception.printStackTrace("Error: ");
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    // the type of the inherited field has no declaration: https://github.com/INRIA/spoon/issues/5414
    @Test
    void testInheritedGenericField() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test extends Command<Integer> {
                    Test(Integer value) {
                        super(value);
                    }

                    public String execute() {
                        return value.toString();
                    }
                }

                class Command<T> {
                    protected final T value;

                    protected Command(T value) {
                        this.value = value;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
