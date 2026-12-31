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

class TestUseEnumCollection extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(ProblemType.USE_ENUM_COLLECTION);

    private void assertEqualsEnumCollection(Problem problem) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage("use-enum-collection")),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testInsertionOrderIsKept() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.HashMap;
                import java.util.HashSet;
                import java.util.LinkedHashMap;
                import java.util.LinkedHashSet;

                public class Test {
                    enum Color { RED, GREEN }

                    public static void main(String[] args) {
                        var map = new HashMap<Color, String>();
                        var set = new HashSet<Color>();
                        var orderedMap = new LinkedHashMap<Color, String>();
                        var orderedSet = new LinkedHashSet<Color>();
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsEnumCollection(problems.next());
        assertEqualsEnumCollection(problems.next());

        problems.assertExhausted();
    }
}
