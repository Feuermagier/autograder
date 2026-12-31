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

class TestCollectionsNCopies extends AbstractCheckTest {
    private static final String LOCALIZED_MESSAGE_KEY = "common-reimplementation";
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.COLLECTIONS_N_COPIES);

    private void assertReimplementation(Problem problem, String suggestion) {
        assertEquals(
            this.linter.translateMessage(
                new LocalizedMessage(
                    LOCALIZED_MESSAGE_KEY,
                    Map.of("suggestion", suggestion)
                )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testListAdd() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    public void foo(List<String> list) {
                        for (int i = 0; i < 10; i++) {
                            list.add(" ");
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(10, \" \"))");

        problems.assertExhausted();
    }

    @Test
    void testCollectionAdd() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Collection;

                public class Test {
                    public void foo(Collection<Integer> collection, int n) {
                        for (int i = 1; i < n; i++) {
                            collection.add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "collection.addAll(Collections.nCopies(n - 1, 1))");

        problems.assertExhausted();
    }

    @Test
    void testRepeatedValueWithSideEffects() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;
                import java.util.Scanner;

                public class Test {
                    private String name = "a";

                    void foo(List<String> list, Scanner scanner, String[] values) {
                        for (int i = 0; i < 5; i++) {
                            list.add(scanner.nextLine());
                        }
                        for (int i = 0; i < 5; i++) {
                            list.add(this.name + values[0]);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(5, this.name + values[0]))");

        problems.assertExhausted();
    }

    @Test
    void testValueReadFromCollection() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    void foo(List<Integer> list, List<Integer> other) {
                        for (int i = 0; i < 5; i++) {
                            list.add(other.get(0));
                        }
                        for (int i = 0; i < 5; i++) {
                            list.add(list.size());
                        }
                        for (int i = 0; i < 5; i++) {
                            list.add(other.removeFirst());
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(5, other.get(0)))");
        problems.assertExhausted();
    }

    @Test
    void testBoundUsesCollection() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    void foo(List<Integer> list) {
                        for (int i = 0; i < 10 - list.size(); i++) {
                            list.add(1);
                        }
                        // the start is only evaluated once
                        for (int i = list.size(); i < 10; i++) {
                            list.add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(10 - list.size(), 1))");
        problems.assertExhausted();
    }

    @Test
    void testInclusiveBoundUsesCollection() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    void foo(List<Integer> list, int n) {
                        for (int i = 0; i <= 10 - list.size(); i++) {
                            list.add(1);
                        }
                        for (int i = 0; i <= n; i++) {
                            list.add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(n + 1, 1))");
        problems.assertExhausted();
    }

    @Test
    void testCompactConstructor() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.ArrayList;
                import java.util.List;

                public record Test(int count) {
                    public Test {
                        List<Integer> list = new ArrayList<>();
                        for (int i = 0; i < 10; i++) {
                            list.add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(10, 1))");
        problems.assertExhausted();
    }

    @Test
    void testNoSet() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.Set;

                public class Test {
                    void foo(Set<Integer> set, int n) {
                        for (int i = 0; i < n; i++) {
                            set.add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testCastCollection() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    void foo(Object values) {
                        for (int i = 0; i < 10; i++) {
                            ((List<Integer>) values).add(1);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "((List<Integer>) values).addAll(Collections.nCopies(10, 1))");
        problems.assertExhausted();
    }

    @Test
    void testCastArgument() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.List;

                public class Test {
                    void foo(List<String> list, Object value) {
                        for (int i = 0; i < 3; i++) {
                            list.add((String) value);
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertReimplementation(problems.next(), "list.addAll(Collections.nCopies(3, (String) value))");
        problems.assertExhausted();
    }
}
