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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestRedundantLoopControlCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.REDUNDANT_LOOP_CONTROL);

    private void assertEqualsRedundant(Problem problem, String suggestion) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "common-reimplementation",
                Map.of("suggestion", suggestion)
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testLeadingBreakInWhileTrue() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        boolean done = false;
                        while (true) {
                            if (done) {
                                break;
                            }
                            done = true;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsRedundant(problems.next(), "while (!done) { ... }");
        problems.assertExhausted();
    }

    @Test
    void testBreakAfterOtherStatement() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        boolean done = false;
                        while (true) {
                            done = true;
                            if (done) {
                                break;
                            }
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testIfWithElse() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        boolean done = false;
                        while (true) {
                            if (done) {
                                break;
                            } else {
                                done = true;
                            }
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testLoopWithOtherCondition() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        boolean done = false;
                        while (!done) {
                            if (done) {
                                break;
                            }
                            done = true;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testLoopsThatAreNotReported() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        boolean done = false;
                        boolean one = false, two = false, three = false, four = false, five = false;
                        while (true) {
                            if (done) {
                                System.out.println("x");
                                break;
                            }
                            done = true;
                        }
                        outer:
                        while (true) {
                            while (true) {
                                if (done) {
                                    break outer;
                                }
                                done = true;
                            }
                        }
                        while (true) {
                            if (one && two && three && four && five) {
                                break;
                            }
                            done = true;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
