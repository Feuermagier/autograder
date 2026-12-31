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

class TestTryBlockSize extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.TRY_BLOCK_SIZE);

    void assertUnnecessaryStatements(Problem problem, String lines) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "try-block-size",
                Map.of(
                    "lines", lines
                )
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testNothingThrows() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            System.out.println("World");
                            System.out.println("!");
                        } catch (Exception e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L7-9");

        problems.assertExhausted();
    }

    @Test
    void testMotivation() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.Scanner;
                
                class InvalidArgumentException extends Exception {
                    public InvalidArgumentException(String message) {
                        super(message);
                    }
                }

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            Scanner scanner = new Scanner(System.in);

                            int[] array = new int[5];
                            int index = 0;
                            String line = scanner.nextLine();
                            
                            for (String part : line.split(":", -1)) {
                                array[index] = parseNumber(part);
                                index += 1;
                            }

                            for (int i = 0; i < array.length; i++) {
                                System.out.println(array[i]);
                            }
                        } catch (InvalidArgumentException e) {
                            System.out.println("Error, %s".formatted(e.getMessage()));
                        }
                    }
                    
                    private static int parseNumber(String string) throws InvalidArgumentException {
                        try {
                            return Integer.parseInt(string);
                        } catch (NumberFormatException e) {
                            throw new InvalidArgumentException("The input \\"%s\\" is not a valid number.".formatted(string));
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L15-19, L26-28");

        problems.assertExhausted();
    }

    @Test
    void testOnlyTrailing() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.Scanner;
                
                class InvalidArgumentException extends Exception {
                    public InvalidArgumentException(String message) {
                        super(message);
                    }
                }

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        Scanner scanner = new Scanner(System.in);
                            
                        int[] array = new int[5];
                        int index = 0;
                        String line = scanner.nextLine();

                        try {
                            for (String part : line.split(":", -1)) {
                                array[index] = parseNumber(part);
                                index += 1;
                            }

                            for (int i = 0; i < array.length; i++) {
                                System.out.println(array[i]);
                            }
                        } catch (InvalidArgumentException e) {
                            System.out.println("Error, %s".formatted(e.getMessage()));
                        }
                    }
                    
                    private static int parseNumber(String string) throws InvalidArgumentException {
                        try {
                            return Integer.parseInt(string);
                        } catch (NumberFormatException e) {
                            throw new InvalidArgumentException("The input \\"%s\\" is not a valid number.".formatted(string));
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L26-28");

        problems.assertExhausted();
    }


    @Test
    void testUsesVariable() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.Scanner;
                
                class InvalidArgumentException extends Exception {
                    public InvalidArgumentException(String message) {
                        super(message);
                    }
                }

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        Scanner scanner = new Scanner(System.in);
                        String line = scanner.nextLine();

                        try {
                            int value = parseNumber(line);

                            for (int i = 0; i < 5; i++) {
                                System.out.println(value);
                            }
                            System.out.println(value);
                        } catch (InvalidArgumentException e) {
                            System.out.println("Error, %s".formatted(e.getMessage()));
                        }
                    }

                    private static int parseNumber(String string) throws InvalidArgumentException {
                        try {
                            return Integer.parseInt(string);
                        } catch (NumberFormatException e) {
                            throw new InvalidArgumentException("The input \\"%s\\" is not a valid number.".formatted(string));
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L20-23");

        problems.assertExhausted();
    }

    @Test
    void testUncaughtJdkException() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.FileReader;
                import java.io.IOException;

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            Integer.parseInt("1");
                            new FileReader("file");
                        } catch (IOException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L10");

        problems.assertExhausted();
    }

    @Test
    void testGenericJdkThrownType() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.IOException;
                import java.util.Optional;

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            Optional.of("a").orElseThrow(() -> new IOException());
                        } catch (IOException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L10");

        problems.assertExhausted();
    }

    @Test
    void testNestedCatchOfSameTypeIsNotThrown() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.FileReader;
                import java.io.IOException;

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            try {
                                new FileReader("file");
                            } catch (IOException e) {
                                System.out.println("Inner");
                            }
                            System.out.println("World");
                        } catch (Exception e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L10-16");

        problems.assertExhausted();
    }

    @Test
    void testNestedCatchOfOtherTypeIsThrown() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.IOException;

                public class Main {
                    private Main() {
                    }

                    private static void read() throws IOException, InterruptedException {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            try {
                                read();
                            } catch (InterruptedException e) {
                                System.out.println("Interrupted");
                            }
                        } catch (IOException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L12");

        problems.assertExhausted();
    }

    @Test
    void testRethrowInNestedCatchIsThrown() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.FileReader;
                import java.io.IOException;

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            try {
                                new FileReader("file");
                            } catch (IOException e) {
                                throw e;
                            }
                        } catch (IOException e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L10");

        problems.assertExhausted();
    }

    @Test
    void testNestedTryWithResourcesIsNotThrown() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.io.FileReader;
                import java.io.IOException;

                public class Main {
                    private Main() {
                    }

                    public static void main(String[] args) {
                        try {
                            System.out.println("Hello");
                            try (FileReader reader = new FileReader("file")) {
                                System.out.println(reader.read());
                            } catch (IOException e) {
                                System.out.println("Inner");
                            }
                        } catch (Exception e) {
                            System.out.println("Error");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertUnnecessaryStatements(problems.next(), "L10-15");

        problems.assertExhausted();
    }
}

