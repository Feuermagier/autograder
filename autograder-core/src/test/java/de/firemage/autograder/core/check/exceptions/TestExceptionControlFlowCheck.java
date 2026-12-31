package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestExceptionControlFlowCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.EXCEPTION_CAUGHT_IN_SURROUNDING_BLOCK);

    private void assertCaught(Problem problem, String exception, int line) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("exception-controlflow-caught", Map.of("exception", exception))),
            this.linter.translateMessage(problem.getExplanation())
        );
        assertEquals(line, problem.getPosition().startLine());
    }

    @Test
    void testThrowThatDoesNotReachTheCatch() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                class Test {
                    void lambda() {
                        try {
                            Runnable runnable = () -> { throw new IllegalStateException(); };
                            Runnable anonymous = new Runnable() {
                                public void run() {
                                    throw new IllegalStateException();
                                }
                            };
                        } catch (IllegalStateException e) {
                            System.out.println("x");
                        }
                    }

                    void caughtInside() {
                        try {
                            try {
                                throw new IllegalStateException();
                            } catch (IllegalStateException e) {
                                System.out.println("inner");
                            }
                        } catch (IllegalStateException e) {
                            System.out.println("outer");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertCaught(problems.next(), "IllegalStateException", 19);
        problems.assertExhausted();
    }

    @Test
    void testThrowThatPassesInnerTry() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                class Test {
                    void passing() {
                        try {
                            try {
                                throw new IllegalStateException();
                            } catch (IllegalArgumentException e) {
                                System.out.println("inner");
                            }
                        } catch (IllegalStateException e) {
                            System.out.println("outer");
                        }
                    }

                    void rethrown() {
                        try {
                            try {
                                System.out.println("x");
                            } catch (IllegalArgumentException e) {
                                throw new IllegalStateException();
                            }
                        } catch (IllegalStateException e) {
                            System.out.println("outer");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertCaught(problems.next(), "IllegalStateException", 9);
        assertCaught(problems.next(), "IllegalStateException", 21);
        problems.assertExhausted();
    }

    @Test
    void testThrowCastToSubtype() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.io.IOException;

                class Test {
                    void test(Exception exception) {
                        try {
                            throw (IOException) exception;
                        } catch (IOException e) {
                            System.out.println("x");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertCaught(problems.next(), "IOException", 7);
        problems.assertExhausted();
    }
}
