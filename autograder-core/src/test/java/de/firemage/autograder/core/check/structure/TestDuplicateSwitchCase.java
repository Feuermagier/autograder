package de.firemage.autograder.core.check.structure;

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

class TestDuplicateSwitchCase extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.DUPLICATE_SWITCH_CASE);

    private void assertEqualsDuplicate(String suggestion, Problem problem) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("common-reimplementation", Map.of("suggestion", suggestion))),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    private ProblemIterator checkTestClass(String code) throws IOException, LinterException {
        return this.checkIterator(StringSourceInfo.fromSourceStrings(Map.of("Test", code)), PROBLEM_TYPES);
    }

    @Test
    void testArrowSwitchReportsGroupOnce() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                enum Command { RUN, STOP, START, BEGIN }

                public static void main(String[] args) {
                    switch (Command.valueOf(args[0])) {
                        case RUN -> System.out.println("a");
                        case STOP -> System.out.println("b");
                        case START -> System.out.println("a");
                        case BEGIN -> System.out.println("a");
                    }
                }
            }
            """);

        assertEqualsDuplicate("case RUN, START, BEGIN -> ...", problems.next());
        problems.assertExhausted();
    }

    @Test
    void testSwitchExpression() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                public static void main(String[] args) {
                    boolean result = switch (args[0]) {
                        case "a" -> true;
                        case "b" -> false;
                        case "c" -> true;
                        default -> false;
                    };
                }
            }
            """);

        assertEqualsDuplicate("case \"a\", \"c\" -> ...", problems.next());
        problems.assertExhausted();
    }

    @Test
    void testConstants() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                private static final String RUN = "run";
                private static final String START = "start";
                private static final String HELLO = "hello";
                private static final String GREETING = "hello";
                private static final String GOODBYE = "goodbye";

                public static void main(String[] args) {
                    switch (args[0]) {
                        case RUN -> System.out.println(HELLO);
                        case START -> System.out.println(GREETING);
                        case "begin" -> System.out.println("hello");
                        case "stop" -> System.out.println(GOODBYE);
                        case Keys.UP -> System.out.println("hello");
                        default -> {}
                    }
                }
            }

            class Keys {
                static final String UP = "up";
            }
            """);

        assertEqualsDuplicate("case RUN, START, \"begin\", Keys.UP -> ...", problems.next());
        problems.assertExhausted();
    }

    @Test
    void testBodiesThatAreNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                private static final String HELLO = "hello";

                public static void main(String[] args) {
                    // only the first difference is a constant with the same value
                    switch (args[0]) {
                        case "x" -> {
                            System.out.println(HELLO);
                            System.out.println("a");
                        }
                        case "y" -> {
                            System.out.println("hello");
                            System.out.println("b");
                        }
                        default -> {}
                    }

                    switch (args.length) {
                        case 1 -> System.out.println("a");
                        case 2 -> System.out.println("b");
                        case 3 -> {}
                        case 4 -> {}
                        default -> System.out.println("a");
                    }

                    // cases with only a break do nothing
                    switch (args.length) {
                        case 1:
                            System.out.println("a");
                            break;
                        case 2:
                            break;
                        case 3:
                            break;
                    }
                }
            }
            """);

        problems.assertExhausted();
    }

    @Test
    void testLargeBodies() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                public static void main(String[] args) {
                    switch (args.length) {
                        case 5 -> {
                            System.out.println("1");
                            System.out.println("2");
                            System.out.println("3");
                            System.out.println("4");
                            System.out.println("5");
                            System.out.println("6");
                            System.out.println("7");
                            System.out.println("8");
                            System.out.println("9");
                            System.out.println("10");
                        }
                        case 6 -> {
                            System.out.println("1");
                            System.out.println("2");
                            System.out.println("3");
                            System.out.println("4");
                            System.out.println("5");
                            System.out.println("6");
                            System.out.println("7");
                            System.out.println("8");
                            System.out.println("9");
                            System.out.println("10");
                        }
                        default -> {}
                    }
                }
            }
            """);

        assertEqualsDuplicate("case 5, 6 -> ...", problems.next());
        problems.assertExhausted();
    }

    @Test
    void testNullAndPatternLabels() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                public static void run(Object value, String text) {
                    switch (text) {
                        case null -> System.out.println("a");
                        case "a" -> System.out.println("a");
                        default -> {}
                    }

                    switch (value) {
                        case Integer number -> System.out.println("a");
                        case String string when string.isEmpty() -> System.out.println("a");
                        default -> {}
                    }
                }

                public static void main(String[] args) {}
            }
            """);

        problems.assertExhausted();
    }

    @Test
    void testFallThrough() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                public static void main(String[] args) {
                    switch (args.length) {
                        case 1:
                            System.out.println("a");
                        case 2:
                            System.out.println("b");
                            break;
                        case 3:
                            System.out.println("c");
                        case 4:
                            System.out.println("b");
                            break;
                        case 5:
                            System.out.println("a");
                    }

                    // case 1 falls through the empty case into case 3
                    switch (args.length) {
                        case 4:
                            System.out.println("b");
                            break;
                        case 1:
                            System.out.println("a");
                        case 2:
                        case 3:
                            System.out.println("b");
                            break;
                    }
                }
            }
            """);

        problems.assertExhausted();
    }

    @Test
    void testStackedLabels() throws IOException, LinterException {
        ProblemIterator problems = this.checkTestClass("""
            public class Test {
                public static void main(String[] args) {
                    switch (args.length) {
                        case 1:
                            System.out.println("a");
                            break;
                        case 2:
                        case 3:
                            System.out.println("a");
                            break;
                    }

                    // default can not be listed with other labels
                    switch (args.length) {
                        case 1:
                            System.out.println("a");
                            break;
                        default:
                        case 2:
                            System.out.println("a");
                            break;
                    }
                }
            }
            """);

        assertEqualsDuplicate("case 1, 2, 3: ...", problems.next());
        problems.assertExhausted();
    }

}
