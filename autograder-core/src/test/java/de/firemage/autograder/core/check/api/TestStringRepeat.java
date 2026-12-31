package de.firemage.autograder.core.check.api;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestStringRepeat extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.COMMON_REIMPLEMENTATION_STRING_REPEAT);

    private void assertReimplementation(Problem problem, String suggestion) {
        assertEquals(
            this.linter.translateMessage(
                new LocalizedMessage(
                    "common-reimplementation",
                    Map.of("suggestion", suggestion)
                )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testRepeatedLiterals() throws LinterException, IOException {
        var problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                String[] strings() {
                    return new String[] {"0000", "abcabcabc", "\\n\\n\\n", "abcab", "", "a", \"""
                        line
                        line
                        \"""};
                }
            }
            """), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "\"0\".repeat(4)");
        assertReimplementation(problems.next(), "\"abc\".repeat(3)");
        assertReimplementation(problems.next(), "\"\\n\".repeat(3)");
        assertReimplementation(problems.next(), "\"line\\n\".repeat(2)");
        problems.assertExhausted();
    }

    @Test
    void testCompileTimeConstants() throws LinterException, IOException {
        var problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            @Test.Label("xxxx")
            public class Test {
                private static final String ZEROS = "0000";

                @interface Label {
                    String value() default "aaaa";
                }

                int classify(String value) {
                    final String stars = "****";
                    return switch (value) {
                        case ZEROS, "!" + "1111", stars -> 1;
                        default -> 0;
                    };
                }
            }
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testLiteralIdentity() throws LinterException, IOException {
        var problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", """
            public class Test {
                boolean same(String value) {
                    synchronized ("1111") {
                        return value == "2222";
                    }
                }
            }
            """), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testSimpleStringRepeat() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private static String repeat(String s, int n) {
                        String result = "";

                        for (int i = 0; i < n; i++) {
                            result += s;
                        }

                        return result;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "result += s.repeat(n)");
        problems.assertExhausted();
    }

    @Test
    void testRepeatCharacterInBuilder() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    void append(StringBuilder sb, char c, int count) {
                        for (int i = 0; i < count; i++) {
                            sb.append(c);
                        }
                        for (int i = 0; i < 3; i++) {
                            sb.append('x');
                        }
                        for (int i = 0; i < count; i++) {
                            sb.append(nextCharacter());
                        }
                        for (int i = 0; i < count; i++) {
                            sb.append(i);
                        }
                    }
                    char nextCharacter() {
                        return 'x';
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "if (count > 0) { sb.repeat(c, count); }");
        assertReimplementation(problems.next(), "sb.repeat('x', 3)");
        problems.assertExhausted();
    }

    @Test
    void testStringRepeatWithCustomStart() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private static String repeat(String s, int n, int start) {
                        String result = "";

                        for (int i = start; i <= n; i++) {
                            result += s;
                        }

                        return result;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "result += s.repeat(n + 1 - start)");
        problems.assertExhausted();
    }

    @Test
    void testRepeatedValueWithSideEffects() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    private String separator;

                    String foo(Scanner scanner, String[] values) {
                        String result = "";
                        for (int i = 0; i < 5; i++) {
                            result += scanner.nextLine();
                        }
                        for (int i = 0; i < 5; i++) {
                            result += this.separator + values[0];
                        }
                        return result;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "result += (this.separator + values[0]).repeat(5)");

        problems.assertExhausted();
    }

    @Test
    void testRepeatedValueWhichIsNoString() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    String foo(char c, int number, char first, char second, int n) {
                        String result = "";
                        for (int i = 0; i < n; i++) {
                            result += c;
                        }
                        for (int i = 0; i < n; i++) {
                            result += number;
                        }
                        for (int i = 0; i < n; i++) {
                            result += first + second;
                        }
                        for (int i = 0; i < n; i++) {
                            result += ' ';
                        }
                        return result;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "result += String.valueOf(c).repeat(n)");
        assertReimplementation(problems.next(), "result += String.valueOf(number).repeat(n)");
        assertReimplementation(problems.next(), "result += String.valueOf(first + second).repeat(n)");
        assertReimplementation(problems.next(), "result += \" \".repeat(n)");
        problems.assertExhausted();
    }

    @Test
    void testBoundUsesResult() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    String foo(String text, int width) {
                        for (int i = 0; i < width - text.length(); i++) {
                            text += " ";
                        }
                        // the start is only evaluated once
                        for (int i = text.length(); i < width; i++) {
                            text += " ";
                        }
                        return text;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "text += \" \".repeat(width - text.length())");
        problems.assertExhausted();
    }

    @Test
    void testInclusiveBoundUsesResult() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    String foo(String text, int width, int n) {
                        for (int i = 0; i <= width - text.length(); i++) {
                            text += " ";
                        }
                        for (int i = 0; i < 3; i++) {
                            text += text;
                        }
                        for (int i = 0; i <= n; i++) {
                            text += " ";
                        }
                        return text;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "text += \" \".repeat(n + 1)");
        problems.assertExhausted();
    }
}
