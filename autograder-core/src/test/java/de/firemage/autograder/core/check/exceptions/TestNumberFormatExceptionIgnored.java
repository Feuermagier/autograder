package de.firemage.autograder.core.check.exceptions;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestNumberFormatExceptionIgnored extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.NUMBER_FORMAT_EXCEPTION_IGNORED);

    void assertEqualsIgnored(Problem problem) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "number-format-exception-ignored"
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testIgnoresException() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        int number = Integer.parseInt("123");
                    }
                    
                    private void catcher() {
                        try {
                            Integer.parseInt("123");
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsIgnored(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testHandlesException() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        try {
                            Integer.parseInt("123");
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }

                    private void catcher() {
                        try {
                            Integer.parseInt("123");
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testHandlesSupertypeOfException() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    private void catcher() {
                        try {
                            Integer.parseInt("123");
                        } catch (IllegalArgumentException e) {
                            System.out.println("Error");
                        }
                    }

                    private void multiCatcher() {
                        try {
                            Integer.parseInt("123");
                        } catch (IllegalStateException | NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }

                    private void unrelatedCatcher() {
                        try {
                            Integer.parseInt("123");
                        } catch (IllegalStateException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        var problem = problems.next();
        assertEqualsIgnored(problem);
        assertEquals(20, problem.getPosition().startLine());
        problems.assertExhausted();
    }

    @Test
    void testIgnoresOwnParseIntMethod() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    private static int parseInt(String text) {
                        return text.length();
                    }

                    private int number(String text) {
                        return parseInt(text);
                    }

                    private void catcher() {
                        try {
                            System.out.println("Start");
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testParseInCatchOrFinallyIsNotHandled() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.Scanner;

                public class Main {
                    private int inCatch(String text) {
                        try {
                            return 1;
                        } catch (NumberFormatException e) {
                            return Integer.parseInt(text);
                        }
                    }

                    private int inFinally(String text) {
                        try {
                            return 1;
                        } catch (NumberFormatException e) {
                            return 2;
                        } finally {
                            Integer.parseInt(text);
                        }
                    }

                    private int inResource(String text) {
                        try (Scanner scanner = new Scanner(String.valueOf(Integer.parseInt(text)))) {
                            return 1;
                        } catch (NumberFormatException e) {
                            return 2;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsIgnored(problems.next());
        assertEqualsIgnored(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testReportsOtherParseMethods() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    private void parsers(String text) {
                        long number1 = Long.parseLong(text);
                        double number2 = Double.parseDouble(text);
                        float number3 = Float.parseFloat(text);
                        short number4 = Short.parseShort(text);
                        byte number5 = Byte.parseByte(text);
                    }

                    private void catcher(String text) {
                        try {
                            Long.parseLong(text);
                            Double.parseDouble(text);
                            Float.parseFloat(text);
                            Short.parseShort(text);
                            Byte.parseByte(text);
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        for (int index = 0; index < 5; index++) {
            assertEqualsIgnored(problems.next());
        }

        problems.assertExhausted();
    }

    @Test
    void testIgnoresOwnParseLongMethod() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    private static long parseLong(String text) {
                        return text.length();
                    }

                    private long number(String text) {
                        return parseLong(text);
                    }

                    private void catcher() {
                        try {
                            System.out.println("Start");
                        } catch (NumberFormatException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testNoExceptionHandling() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void main(String[] args) {
                        int number = Integer.parseInt("123");
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

}


