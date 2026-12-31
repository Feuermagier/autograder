package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

class TestSelfAssignmentCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.REDUNDANT_SELF_ASSIGNMENT);

    @Test
    void testSelfAssignment() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public int doA(int a) {
                        a = a;
                        return a;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.next();
        problems.assertExhausted();
    }

    @Test
    void testNarrowingCastAssignmentIsIgnored() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public double doA(double a) {
                        double b = a;
                        b = (int) b;
                        return b;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testCastToSameTypeIsStillReported() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public double doA(double a) {
                        double b = a;
                        b = (double) b;
                        return b;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.next();
        problems.assertExhausted();
    }

    @Test
    void testCompoundAssignmentIsIgnored() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public int doA(int a) {
                        a += a;
                        return a;
                    }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
