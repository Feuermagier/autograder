package de.firemage.autograder.core.check.general;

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

class TestScannerClosedCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.SCANNER_MUST_BE_CLOSED);

    private void assertEqualsNotClosed(Problem problem, int line) {
        assertEquals(line, problem.getPosition().startLine());
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("scanner-closed")),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testNeverClosed() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    void run() {
                        Scanner scanner = new Scanner(System.in);
                        scanner.next();
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsNotClosed(problems.next(), 5);
        problems.assertExhausted();
    }

    // closing a scanner closes System.in, which can not be opened again, so one close() is enough for all scanners
    @Test
    void testOtherScannerClosed() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    void run() {
                        Scanner first = new Scanner(System.in);
                        first.next();
                        Scanner second = new Scanner(System.in);
                        second.next();
                        second.close();
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testClosedElsewhere() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    private Scanner field;

                    void run() {
                        this.field = new Scanner("a");
                        this.field.close();

                        Scanner resource = new Scanner("b");
                        try (resource) {
                            resource.next();
                        }

                        try (Scanner declared = new Scanner("c")) {
                            declared.next();
                        }

                        Scanner passed = new Scanner("d");
                        this.use(passed);
                    }

                    void use(Scanner scanner) {
                        scanner.close();
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testClosedThroughCast() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    void run() throws Exception {
                        Scanner scanner = new Scanner(System.in);
                        scanner.next();
                        ((AutoCloseable) scanner).close();
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testClosedThroughCastElement() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    void run() {
                        Scanner scanner = new Scanner(System.in);
                        scanner.next();
                        Object[] holder = {scanner};
                        ((Scanner) holder[0]).close();
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
