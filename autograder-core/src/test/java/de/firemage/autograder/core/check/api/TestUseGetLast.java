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

class TestUseGetLast extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.USE_GET_LAST);

    private void assertEqualsGetLast(Problem problem, String original, String suggestion) {
        assertEquals(
            this.linter.translateMessage(
                new LocalizedMessage(
                    "suggest-replacement",
                    Map.of("original", original, "suggestion", suggestion)
                )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testReportLocalList() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                private static final int ONE = 1;

                String last(List<String> names) {
                    return names.get(names.size() - 1);
                }

                String lastWithConstant(List<String> names) {
                    return names.get(names.size() - ONE);
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsGetLast(problems.next(), "names.get(names.size() - 1)", "names.getLast()");
        assertEqualsGetLast(problems.next(), "names.get(names.size() - ONE)", "names.getLast()");
        problems.assertExhausted();
    }

    @Test
    void testReportFieldAndSubtype() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.ArrayList;
            import java.util.List;

            public class Main {
                private final List<String> names = new ArrayList<>();

                String lastOfField() {
                    return this.names.get(this.names.size() - 1);
                }

                String lastOfImplicitField() {
                    return names.get(names.size() - 1);
                }

                String lastOfArrayList() {
                    ArrayList<String> copy = new ArrayList<>(names);
                    return copy.get(copy.size() - 1);
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsGetLast(problems.next(), "this.names.get(this.names.size() - 1)", "this.names.getLast()");
        assertEqualsGetLast(problems.next(), "names.get(names.size() - 1)", "names.getLast()");
        assertEqualsGetLast(problems.next(), "copy.get(copy.size() - 1)", "copy.getLast()");
        problems.assertExhausted();
    }

    @Test
    void testReportCaughtAsRuntimeExceptionOrInCatch() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                String lastCaughtAsRuntimeException(List<String> names) {
                    try {
                        return names.get(names.size() - 1);
                    } catch (RuntimeException exception) {
                        return null;
                    }
                }

                String lastInCatch(List<String> names) {
                    try {
                        return "";
                    } catch (IndexOutOfBoundsException exception) {
                        return names.get(names.size() - 1);
                    }
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES);

        assertEqualsGetLast(problems.next(), "names.get(names.size() - 1)", "names.getLast()");
        assertEqualsGetLast(problems.next(), "names.get(names.size() - 1)", "names.getLast()");
        problems.assertExhausted();
    }

    @Test
    void testIgnoreOtherCalls() throws LinterException, IOException {
        this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.ArrayList;
            import java.util.List;

            public class Main {
                static class Bag {
                    int size() {
                        return 0;
                    }

                    String get(int index) {
                        return "";
                    }
                }

                private final List<String> names = new ArrayList<>();

                List<String> getNames() {
                    return names;
                }

                String first(List<String> names) {
                    return names.get(0);
                }

                String secondToLast(List<String> names) {
                    return names.get(names.size() - 2);
                }

                String otherList(List<String> names, List<String> other) {
                    return names.get(other.size() - 1);
                }

                String lastOfOther(Main other) {
                    return this.names.get(other.names.size() - 1);
                }

                String callAsReceiver() {
                    return getNames().get(getNames().size() - 1);
                }

                Main next() {
                    return new Main();
                }

                String callInReceiver() {
                    return next().names.get(next().names.size() - 1);
                }

                String bag(Bag bag) {
                    return bag.get(bag.size() - 1);
                }

                void remove(List<String> names) {
                    names.remove(names.size() - 1);
                }

                void set(List<String> names) {
                    names.set(names.size() - 1, "");
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES).assertExhausted();
    }

    @Test
    void testIgnoreCaughtIndexOutOfBounds() throws LinterException, IOException {
        this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
            import java.util.List;

            public class Main {
                String inTry(List<String> names) {
                    try {
                        return names.get(names.size() - 1);
                    } catch (IndexOutOfBoundsException exception) {
                        return null;
                    }
                }

                String inMultiCatch(List<String> names) {
                    try {
                        return names.get(names.size() - 1);
                    } catch (IllegalStateException | IndexOutOfBoundsException exception) {
                        return null;
                    }
                }

                String inOuterTry(List<String> names) {
                    try {
                        for (String name : names) {
                            if (name.isEmpty()) {
                                return names.get(names.size() - 1);
                            }
                        }
                    } catch (IndexOutOfBoundsException exception) {
                        return null;
                    }
                    return null;
                }

                public static void main(String[] args) {}
            }
            """
        ), PROBLEM_TYPES).assertExhausted();
    }
}
