package de.firemage.autograder.core.check.api;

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

class TestUseContains extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.USE_CONTAINS);
    private static final List<ProblemType> PROBLEM_TYPES_FREQUENCY = List.of(ProblemType.USE_COLLECTIONS_FREQUENCY);

    private void assertEqualsContains(Problem problem, String suggestion) {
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
    void testFlagInArray() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            public class Main {
                boolean search(String[] names, String value) {
                    boolean found = false;
                    for (String name : names) {
                        if (name.equals(value)) {
                            found = true;
                        }
                    }
                    return found;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsContains(problems.next(), "Arrays.asList(names).contains(value)");
        problems.assertExhausted();
    }

    @Test
    void testReturnInList() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                int search(List<String> names, String value) {
                    for (String name : names) {
                        if (value.equals(name)) {
                            return 1;
                        }
                    }
                    return 2;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsContains(problems.next(), "names.contains(value)");
        problems.assertExhausted();
    }

    @Test
    void testEnumWithBreak() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                enum Color { RED, GREEN }

                int search(List<Color> colors) {
                    int count = 0;
                    for (Color color : colors) {
                        if (color == Color.GREEN) {
                            count++;
                            break;
                        }
                    }
                    return count;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsContains(problems.next(), "colors.contains(Color.GREEN)");
        problems.assertExhausted();
    }

    @Test
    void testThrow() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                void check(List<String> names, String value) {
                    for (String name : names) {
                        if (name.equals(value)) {
                            throw new IllegalArgumentException(value);
                        }
                    }
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsContains(problems.next(), "names.contains(value)");
        problems.assertExhausted();
    }

    @Test
    void testElementUsedInBody() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                String search(List<String> names, String value) {
                    for (String name : names) {
                        if (name.equals(value)) {
                            return name;
                        }
                    }
                    return null;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testCounting() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                int count(List<String> names, String value) {
                    int count = 0;
                    for (String name : names) {
                        if (name.equals(value)) {
                            count++;
                        }
                    }
                    return count;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testLoopsThatDoMore() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                boolean searchIgnoringCase(List<String> names, String value) {
                    for (String name : names) {
                        if (name.equalsIgnoreCase(value)) {
                            return true;
                        }
                    }
                    return false;
                }

                int searchAndCountOthers(List<String> names, String value) {
                    int others = 0;
                    for (String name : names) {
                        if (name.equals(value)) {
                            break;
                        } else {
                            others++;
                        }
                    }
                    return others;
                }

                boolean searchAndPrint(List<String> names, String value) {
                    boolean found = false;
                    for (String name : names) {
                        if (name.equals(value)) {
                            System.out.println(value);
                            found = true;
                        }
                    }
                    return found;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    // Arrays.asList does not work for arrays of primitives
    @Test
    void testPrimitiveArray() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            public class Main {
                boolean search(int[] numbers, Integer value) {
                    for (int number : numbers) {
                        if (value.equals(number)) {
                            return true;
                        }
                    }
                    return false;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testReferenceComparison() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                boolean search(List<String> names, String value) {
                    for (String name : names) {
                        if (name == value) {
                            return true;
                        }
                    }
                    return false;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testValueWithSideEffect() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                boolean search(List<String> names, List<String> queue) {
                    for (String name : names) {
                        if (name.equals(queue.removeFirst())) {
                            return true;
                        }
                    }
                    return false;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    // the implicit this cannot be written in the suggestion
    @Test
    void testImplicitThis() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                boolean search(List<String> names) {
                    for (String name : names) {
                        if (equals(name)) {
                            return true;
                        }
                    }
                    return false;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testCountInArray() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            public class Main {
                private int count = 0;

                int count(String[] names, String value) {
                    for (String name : names) {
                        if (name.equals(value)) {
                            count++;
                        }
                    }
                    return count;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES_FREQUENCY);

        assertEqualsContains(problems.next(), "Collections.frequency(Arrays.asList(names), value)");
        problems.assertExhausted();
    }

    @Test
    void testCountWithOperatorAssignment() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                int count(List<String> names, String value) {
                    int count = 0;
                    for (String name : names) {
                        if (name.equals(value)) {
                            count += 1;
                        }
                    }
                    return count;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES_FREQUENCY);

        assertEqualsContains(problems.next(), "Collections.frequency(names, value)");
        problems.assertExhausted();
    }

    // the value changes while the loop counts, += on a String only appends
    @Test
    void testCounterInValueOrString() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                int count(List<Integer> numbers) {
                    int count = 0;
                    for (Integer number : numbers) {
                        if (number.equals(count)) {
                            count++;
                        }
                    }
                    return count;
                }

                String concatenate(List<String> names, String value) {
                    String text = "";
                    for (String name : names) {
                        if (name.equals(value)) {
                            text += 1;
                        }
                    }
                    return text;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES_FREQUENCY);

        problems.assertExhausted();
    }

    @Test
    void testReturnInCastList() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                int search(Object names, String value) {
                    for (String name : (List<String>) names) {
                        if (value.equals(name)) {
                            return 1;
                        }
                    }
                    return 2;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsContains(problems.next(), "((List<String>) names).contains(value)");
        problems.assertExhausted();
    }
}
