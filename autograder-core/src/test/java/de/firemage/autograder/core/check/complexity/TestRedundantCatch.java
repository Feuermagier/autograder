package de.firemage.autograder.core.check.complexity;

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

class TestRedundantCatch extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.REDUNDANT_CATCH);

    private void assertRedundantCatch(Problem problem, int line) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("redundant-catch")),
            this.linter.translateMessage(problem.getExplanation())
        );
        assertEquals(line, problem.getPosition().startLine());
    }

    @Test
    void testRethrowBeforeCatchOfSupertype() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.io.FileNotFoundException;
                import java.io.FileReader;
                import java.io.IOException;

                class Test {
                    void multiple() throws IOException {
                        try {
                            new FileReader("x").close();
                        } catch (FileNotFoundException | IllegalStateException e) {
                            throw e;
                        } catch (IOException e) {
                            System.out.println("x");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testRethrowWithoutHandlingCatch() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.io.FileNotFoundException;
                import java.io.FileReader;
                import java.io.IOException;

                class Test {
                    void unrelated() throws IOException {
                        try {
                            new FileReader("x").close();
                        } catch (FileNotFoundException e) {
                            throw e;
                        } catch (IllegalStateException e) {
                            System.out.println("x");
                        }
                    }

                    void rethrownAgain() throws IOException {
                        try {
                            new FileReader("x").close();
                        } catch (FileNotFoundException e) {
                            throw e;
                        } catch (IOException e) {
                            throw e;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertRedundantCatch(problems.next(), 10);
        assertRedundantCatch(problems.next(), 22);
        problems.assertExhausted();
    }

    @Test
    void testUnnamedCatchVariable() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.io.FileReader;
                import java.io.IOException;

                class Test {
                    void unnamed() throws IOException {
                        try {
                            new FileReader("x").close();
                        } catch (IllegalStateException _) {
                            System.out.println("x");
                        } catch (IOException e) {
                            throw e;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertRedundantCatch(problems.next(), 11);
        problems.assertExhausted();
    }
}
