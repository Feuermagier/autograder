package de.firemage.autograder.core.check.general;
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

class TestStringCompareCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.STRING_COMPARE_BY_REFERENCE);

    private void assertEqualsSuggestion(Problem problem, String original, String suggestion) {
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
    void testHiddenUnusedParentField() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Main",
                    """
                        public class Main {
                            public static void main(String[] args) {
                                String a = "hello";
                                String b = "hello";
                                
                                if (a == b) {
                                    System.out.println("Equal");
                                }
                            }
                        }
                        """
                )
            )
        ), PROBLEM_TYPES);

        assertEqualsSuggestion(problems.next(), "a == b", "a.equals(b)");

        problems.assertExhausted();
    }

    @Test
    void testNotEqualsWithConcatenationAndCastKeepsReceiverInParentheses() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    boolean test(String a, String b, Object o) {
                        boolean first = a + "x" != b;
                        boolean second = (String) o != b;
                        return first || second;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsSuggestion(problems.next(), "a + \"x\" != b", "!(a + \"x\").equals(b)");
        assertEqualsSuggestion(problems.next(), "(String) o != b", "!((String) o).equals(b)");

        problems.assertExhausted();
    }

    @Test
    void testBothOperandsCastFromObject() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    boolean test(Object a, Object b) {
                        return (String) a == (String) b;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsSuggestion(problems.next(), "(String) a == (String) b", "((String) a).equals((String) b)");

        problems.assertExhausted();
    }

    @Test
    void testCastNull() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                public class Main {
                    boolean test(Object a) {
                        return a == (String) null;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}


