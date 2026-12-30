package de.firemage.autograder.core.check;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestCheckConflict extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.UNUSED_DIAMOND_OPERATOR,
        ProblemType.DO_NOT_USE_RAW_TYPES,
        ProblemType.UNCHECKED_TYPE_CAST
    );

    @Test
    void testMissingTypeAscriptionConflict() throws LinterException, IOException {
        // See https://github.com/Feuermagier/autograder/issues/672
        // and https://github.com/Feuermagier/autograder/issues/636
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Main",
            """
                import java.util.ArrayList;
                import java.util.List;

                public class Main {
                    private List<Integer> myList = new ArrayList();
                    
                    public static void main(String[] args) {
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEquals(ProblemType.DO_NOT_USE_RAW_TYPES, problems.next().getProblemType());

        problems.assertExhausted();
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        useHeadersInDisplayName = true,
        value = {
            " Statement                                                      | Expected                                  ",
            // there is no cast, so only the raw type should be reported:
            " List<Integer> a = new ArrayList();                             | DO_NOT_USE_RAW_TYPES                      ",
            " this.field = new ArrayList();                                  | DO_NOT_USE_RAW_TYPES                      ",
            " map.put(0, new ArrayList());                                   | DO_NOT_USE_RAW_TYPES                      ",
            " Supplier<List<Integer>> a = () -> { return new ArrayList(); }; | DO_NOT_USE_RAW_TYPES                      ",
            " List<Integer>[] a = new List[1];                               | DO_NOT_USE_RAW_TYPES                      ",
            // the raw type is reported where the variable is declared:
            " List raw = null; List<Integer> a = raw;                        | DO_NOT_USE_RAW_TYPES                      ",
            // there is an unchecked cast:
            " T[] a = (T[]) new Object[1];                                   | UNCHECKED_TYPE_CAST                       ",
            " List<Integer> a = (List<Integer>) object;                      | UNCHECKED_TYPE_CAST                       ",
            // there are two different problems:
            " List<Integer>[] a = (List<Integer>[]) new List[1];             | DO_NOT_USE_RAW_TYPES, UNCHECKED_TYPE_CAST ",
            " List<Integer> a = (List<Integer>) new ArrayList();             | DO_NOT_USE_RAW_TYPES, UNCHECKED_TYPE_CAST ",
            // unrelated to raw types:
            " List<Integer> a = new ArrayList<Integer>();                    | UNUSED_DIAMOND_OPERATOR                   ",
            " List<Integer> a = new ArrayList<>();                           |                                           ",
        }
    )
    void testRawTypesAndCasts(String statement, String expected) throws LinterException, IOException {
        List<String> problemTypes = this.check(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.ArrayList;
                import java.util.List;
                import java.util.Map;
                import java.util.function.Supplier;

                public class Test<T> {
                    private List<Integer> field;

                    void test(Map<Integer, List<Integer>> map, Object object) {
                        %s
                    }
                }
                """.formatted(statement)
        ), PROBLEM_TYPES).stream().map(problem -> problem.getProblemType().toString()).sorted().toList();

        assertEquals(expected == null ? List.of() : List.of(expected.split(", ")), problemTypes);
    }
}
