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

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestEqualsHashCodeComparableContract extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.EQUALS_HASHCODE_COMPARABLE_CONTRACT);

    private void assertEqualsHashCodeComparableContract(Problem problem) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("equals-hashcode-comparable-contract")),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testEqualsWithOtherParameterType() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    static class Point {
                        private final int x;
                        private final int y;

                        Point(int x, int y) {
                            this.x = x;
                            this.y = y;
                        }

                        // this is an overload, not the equals of the contract
                        public boolean equals(Point other) {
                            return this.x == other.x && this.y == other.y;
                        }

                        @Override
                        public int hashCode() {
                            return 31 * this.x + this.y;
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsHashCodeComparableContract(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testNoOverriddenEquals() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean equals(Test other) {
                        return other != null;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
