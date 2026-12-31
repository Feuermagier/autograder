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

class TestMathReimplementation extends AbstractCheckTest {
    private static final String LOCALIZED_MESSAGE_KEY = "common-reimplementation";
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.COMMON_REIMPLEMENTATION_SQRT,
        ProblemType.COMMON_REIMPLEMENTATION_HYPOT,
        ProblemType.COMMON_REIMPLEMENTATION_MAX_MIN
    );

    private void assertEqualsReimplementation(Problem problem, String suggestion) {
        assertEquals(
            this.linter.translateMessage(
                new LocalizedMessage(
                    LOCALIZED_MESSAGE_KEY,
                    Map.of(
                        "suggestion", suggestion
                    )
                )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testSqrt() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private int sqrt(int x) {
                        return (int) Math.pow(x, 0.5);
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "Math.sqrt(x)");

        problems.assertExhausted();
    }

    @Test
    void testHypot() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private double exampleA(int x, int y) {
                        return Math.sqrt(x * x + y * y);
                    }

                    private double exampleB(int x, int y) {
                        return Math.sqrt(Math.pow(x, 2) + y * y);
                    }

                    private double exampleC(int x, int y) {
                        return Math.sqrt(Math.pow(x, 2) + Math.pow(y, 2));
                    }
                    
                    private double exampleD(int x, int y) {
                        return Math.pow(Math.pow(x, 2) + Math.pow(y, 2), 0.5);
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "Math.hypot(x, y)");
        assertEqualsReimplementation(problems.next(), "Math.hypot(x, y)");
        assertEqualsReimplementation(problems.next(), "Math.hypot(x, y)");
        assertEqualsReimplementation(problems.next(), "Math.hypot(x, y)");

        problems.assertExhausted();
    }


    @Test
    void testMax() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void foo(int a, int b) {
                        int left = a;
                        int right = b;
                        
                        if (left < right) {
                            left = right;
                        }

                        if (left <= right) {
                            left = right;
                        }

                        if (right > left) {
                            left = right;
                        }

                        if (right >= left) {
                            left = right;
                        }

                        if (0 >= left) {
                            left = 0;
                        }
                        
                        if (1 > left) {
                            left = 1;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);


        List<String> expectedProblems = List.of(
            "left = Math.max(left, right)",
            "left = Math.max(left, right)",
            "left = Math.max(left, right)",
            "left = Math.max(left, right)",
            "left = Math.max(left, 0)",
            "left = Math.max(left, 1)"
        );

        for (String expectedProblem : expectedProblems) {
            assertEqualsReimplementation(problems.next(), expectedProblem);
        }

        problems.assertExhausted();
    }

    @Test
    void testMaxMinAssignmentToNarrowTypeNeedsCast() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void foo(char a, short s, int i) {
                        if (a < 'c') {
                            a = 'c';
                        }

                        if (s > 2) {
                            s = 2;
                        }

                        if (i < 3) {
                            i = 3;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "a = (char) Math.max(a, 'c')");
        assertEqualsReimplementation(problems.next(), "s = (short) Math.min(s, 2)");
        assertEqualsReimplementation(problems.next(), "i = Math.max(i, 3)");

        problems.assertExhausted();
    }

    @Test
    void testMaxMinCompoundAssignmentIsIgnored() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static int then(int a, int b) {
                        if (a < b) {
                            a += b;
                        }
                        return a;
                    }

                    public static int otherwise(int a, int b) {
                        int m = 0;
                        if (a < b) {
                            m = b;
                        } else {
                            m += a;
                        }
                        return m;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testMaxChangedAssignment() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.List;

                public class Main {
                    public static void foo(int longestTrip, List<Integer> trip) {
                        if (longestTrip < trip.size()) {
                            longestTrip = trip.size() - 1;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testMin() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void foo(int a, int b) {
                        int left = a;
                        int right = b;
                        
                        if (right < left) {
                            left = right;
                        }

                        if (right <= left) {
                            left = right;
                        }

                        if (left > right) {
                            left = right;
                        }

                        if (left >= right) {
                            left = right;
                        }

                        if (left >= 0) {
                            left = 0;
                        }
                        
                        if (left > 1) {
                            left = 1;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);


        List<String> expectedProblems = List.of(
            "left = Math.min(left, right)",
            "left = Math.min(left, right)",
            "left = Math.min(left, right)",
            "left = Math.min(left, right)",
            "left = Math.min(left, 0)",
            "left = Math.min(left, 1)"
        );

        for (String expectedProblem : expectedProblems) {
            assertEqualsReimplementation(problems.next(), expectedProblem);
        }

        problems.assertExhausted();
    }


    @Test
    void testMinMaxWithElse() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    public static void foo(int a, int b) {
                        int result = 0;

                        if (a < b) {
                            result = a;
                        } else {
                            result = b;
                        }

                        if (a <= b) {
                            result = a;
                        } else {
                            result = b;
                        }

                        if (a < b) {
                            result = b;
                        } else {
                            result = a;
                        }

                        if (a <= b) {
                            result = b;
                        } else {
                            result = a;
                        }
                        
                    }
                }
                """
        ), PROBLEM_TYPES);

        List<String> expectedProblems = List.of(
            "result = Math.min(b, a)",
            "result = Math.min(b, a)",
            "result = Math.max(a, b)",
            "result = Math.max(a, b)"
        );

        for (String expectedProblem : expectedProblems) {
            assertEqualsReimplementation(problems.next(), expectedProblem);
        }

        problems.assertExhausted();
    }

    @Test
    void testOperandsWithSideEffects() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Scanner;

                public class Test {
                    private int max;

                    void foo(int a, Scanner scanner, int[] values) {
                        if (a < scanner.nextInt()) {
                            a = scanner.nextInt();
                        }
                        if (scanner.nextInt() > a) {
                            a = scanner.nextInt();
                        }
                        double b = Math.sqrt(scanner.nextInt() * scanner.nextInt() + a * a);
                        if (this.max < values[0]) {
                            this.max = values[0];
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "this.max = Math.max(this.max, values[0])");

        problems.assertExhausted();
    }

    @Test
    void testOperandsWithCalls() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.ArrayList;
                import java.util.List;

                public class Test {
                    record Point(int x) {}

                    static class Person {
                        private int age;
                        private int count;

                        int getAge() {
                            return this.age;
                        }

                        int nextCount() {
                            this.count += 1;
                            return this.count;
                        }
                    }

                    static class Base {
                        private int y;

                        int getY() {
                            return this.y;
                        }
                    }

                    static class Sub extends Base {
                        @Override
                        int getY() {
                            return 0;
                        }
                    }

                    static class Counter extends ArrayList<Integer> {
                        private int reads;

                        @Override
                        public Integer get(int index) {
                            this.reads++;
                            return super.get(index);
                        }
                    }

                    private Person person = new Person();

                    Person next() {
                        this.person = new Person();
                        return this.person;
                    }

                    void foo(int max, Person p, Point point, String word, List<Integer> values, Base base, Counter counter) {
                        if (max < p.getAge()) {
                            max = p.getAge();
                        }
                        if (max < point.x()) {
                            max = point.x();
                        }
                        if (max < word.length()) {
                            max = word.length();
                        }
                        if (max < values.get(0)) {
                            max = values.get(0);
                        }
                        if (max < p.nextCount()) {
                            max = p.nextCount();
                        }
                        if (max < next().getAge()) {
                            max = next().getAge();
                        }
                        if (max < base.getY()) {
                            max = base.getY();
                        }
                        if (max < counter.get(0)) {
                            max = counter.get(0);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "max = Math.max(max, p.getAge())");
        assertEqualsReimplementation(problems.next(), "max = Math.max(max, point.x())");
        assertEqualsReimplementation(problems.next(), "max = Math.max(max, word.length())");
        assertEqualsReimplementation(problems.next(), "max = Math.max(max, values.get(0))");
        problems.assertExhausted();
    }

    @Test
    void testOperandsReadFromMaps() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Map;

                public class Test {
                    void foo(int max, Map<String, Integer> ages, Map.Entry<String, Integer> entry) {
                        if (max < ages.get("a")) {
                            max = ages.get("a");
                        }
                        if (max < entry.getValue()) {
                            max = entry.getValue();
                        }
                        if (max < ages.remove("a")) {
                            max = ages.remove("a");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "max = Math.max(max, ages.get(\"a\"))");
        assertEqualsReimplementation(problems.next(), "max = Math.max(max, entry.getValue())");
        problems.assertExhausted();
    }

    @Test
    void testOperandsWithNestedCalls() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private int x;

                    int getX() {
                        return this.x;
                    }

                    int getDoubleX() {
                        return getX() + getX();
                    }

                    int ping() {
                        return pong();
                    }

                    int pong() {
                        return ping();
                    }

                    void foo(int max) {
                        if (max < getDoubleX()) {
                            max = getDoubleX();
                        }
                        if (max < ping()) {
                            max = ping();
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsReimplementation(problems.next(), "max = Math.max(max, getDoubleX())");
        problems.assertExhausted();
    }
}
