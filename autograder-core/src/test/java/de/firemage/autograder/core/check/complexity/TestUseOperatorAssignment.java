package de.firemage.autograder.core.check.complexity;
import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestUseOperatorAssignment extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.USE_OPERATOR_ASSIGNMENT);

    private void assertUseOperatorAssignment(Problem problem, String suggestion) {
        assertEquals(
            this.linter.translateMessage(
                new LocalizedMessage(
                    "common-reimplementation",
                    Map.of("suggestion", suggestion)
                )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        useHeadersInDisplayName = true,
        value = {
            " Expression          | Arguments             | Expected     ",
            " a = a + b           | int a, int b          | a += b       ",
            " a = a - b           | int a, int b          | a -= b       ",
            " a = a * b           | int a, int b          | a *= b       ",
            " a = a / b           | int a, int b          | a /= b       ",
            " a = a % b           | int a, int b          | a %= b       ",
            " a = b + a           | int a, int b          | a += b       ",
            " a = b - a           | int a, int b          |              ",
            " a = b * a           | int a, int b          | a *= b       ",
            " a = b / a           | int a, int b          |              ",
            " a = b % a           | int a, int b          |              ",
            " arr[0] = arr[0] + 1 | int[] arr             | arr[0] += 1  ",
            " arr[0] = arr[1] + 1 | int[] arr             |              ",
            " a = a - b + c       | int a, int b, int c   | a -= b - c   ",
            " a = b - c + a       | int a, int b, int c   | a += b - c   ",
            " a = (b + c) * a     | int a, int b, int c   | a *= b + c   ",
            " a = b + c * a       | int a, int b, int c   |              ",
            " a = b - a + c       | int a, int b, int c   |              ",
            " a = a + b + c - b   | int a, int b, int c   | a += b + c - b ",
            " s = s + \" \"       | String s              | s += \" \"   ",
            " s = \" \" + s       | String s              |              ",
            " s = s + s + s       | String s              | s += s + s   ",
            " s1 = s2 + s1 + s2   | String s1, String s2  |              ",
            " s1 = s1 + s2 + s2   | String s1, String s2  | s1 += s2 + s2",
            " s1 = s2 + s2 + s1   | String s1, String s2  |              ",
            " a = a - b - c       | int a, int b, int c   | a -= b + c   ",
            " a = a - (b - c)     | int a, int b, int c   | a -= b - c   ",
            " a = b - (a + c)     | int a, int b, int c   |              ",
            " a = a - (int) (b - c) | int a, double b, double c | a -= (int) (b - c) ",
            " c = (char) (c + 1)  | char c                | c += 1       ",
            " a = a / b / c       | int a, int b, int c   | a /= b * c   ",
            " a = a / (b / c)     | int a, int b, int c   | a /= b / c   ",
            " s = s + b           | String s, int b       | s += b       ",
            " s = s + b + c       | String s, int b, int c |              ",
            " s = s + b + c + d   | String s, int b, int c, String d |              ",
            " s = s + b + c       | String s, String b, int c | s += b + c   ",
            " s = s + b + c       | String s, int b, String c | s += b + c   ",
            " s = s + (b + c)     | String s, int b, int c | s += b + c   ",
            " s = s + b + (c + d) | String s, String b, int c, int d | s += b + (c + d) ",
            " s = s + 1 + (String) value | String s, Object value | s += 1 + (String) value ",
            " a = b & a           | int a, int b          | a &= b       ",
            " 'a = b | a'         | int a, int b          | 'a |= b'     ",
            " a = a >>> b         | int a, int b          | a >>>= b     ",
            " a = b >>> a         | int a, int b          |              ",
            " o = \"a\" + o       | Object o               |              ",
            " o = o + \"a\"       | Object o               | o += \"a\"   ",
            " o = (Object) (\"a\" + o) | Object o         |              ",
            " a = (short) (a + 1) | int a                 |              ",
            " a = (int) (a * 0.5) | int a                 | a *= 0.5     ",
            " l = l * a * b       | long l, int a, int b   | l *= (long) a * b ",
            " l = l - a - b       | long l, int a, int b   | l -= (long) a + b ",
            " d = d / a / b       | double d, int a, int b | d /= (double) a * b ",
            " l = a * b * l       | long l, int a, int b   | l *= a * b  ",
            " l = l + a + b       | long l, int a, long b  | l += a + b  ",
            " l = l & a & b       | long l, int a, int b   | l &= a & b  ",
            " l = l * a * b       | Long l, int a, int b   | l *= (long) a * b ",
            " l = a + b + l + c   | long l, int a, int b, int c | l += (long) a + b + c ",
            " f = f + (int) d + b | float f, double d, int b | f += (float) (int) d + b ",
        }
    )
    void testDifferentTypes(String expression, String arguments, String expected) throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            "public class Test { public void foo(%s) { %s; } }".formatted(
                arguments,
                expression
            )
        ), PROBLEM_TYPES);

        if (expected != null) {
            assertUseOperatorAssignment(problems.next(), expected);
        }

        problems.assertExhausted();
    }
}


