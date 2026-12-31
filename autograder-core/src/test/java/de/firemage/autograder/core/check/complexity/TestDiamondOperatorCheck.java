package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestDiamondOperatorCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.UNUSED_DIAMOND_OPERATOR
    );

    void assertRedundantDiamondOperator(Problem problem, String typeArgument) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "use-diamond-operator",
                Map.of("type", typeArgument)
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    private void assertReported(String code, String... expected) throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString("Test", code), PROBLEM_TYPES);

        for (String typeArgument : expected) {
            assertRedundantDiamondOperator(problems.next(), typeArgument);
        }

        problems.assertExhausted();
    }

    @Test
    void testLocalVariableAssignment() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Example",
                    """
                        import java.util.ArrayList;
                        import java.util.List;

                        public class Example {
                            public static void main(String[] args) {
                                List<String> list = new ArrayList<String>();
                            }
                        }
                        """
                )
            )
        ), PROBLEM_TYPES);

        assertRedundantDiamondOperator(problems.next(), "<String>");

        problems.assertExhausted();
    }

    @Test
    void testMethodReturn() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "ReproduceIssueInReturn",
                    """
                        public class ReproduceIssueInReturn {
                            static class Pair<L, U> {
                                public Pair(L l, U u) {}
                            }
                        
                            enum VegetableType {
                                TOMATO,
                                POTATO,
                                CARROT
                            }
                        
                        
                            Pair<VegetableType, Integer> makePair(VegetableType vegetable, int price) {
                                return new Pair<VegetableType, Integer>(vegetable, price); /*# not ok #*/
                            }
                        }
                        """
                )
            )
        ), PROBLEM_TYPES);

        assertRedundantDiamondOperator(problems.next(), "<VegetableType, Integer>");

        problems.assertExhausted();
    }

    @Test
    void testSuperCall() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "ReproduceSuperCallIssue",
                    """
                        import java.util.ArrayList;
                        import java.util.List;

                        public class ReproduceSuperCallIssue {
                            enum A {
                                B, C;
                            }
                        
                            class C {
                                C(List<A> list) {
                                    // ...
                                }
                            }
                        
                            class F extends C {
                                F() {
                                    super(new ArrayList<A>(List.of(A.B, A.C))); /*# false negative #*/
                                }
                            }
                        }
                        """
                )
            )
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        useHeadersInDisplayName = true,
        value = {
            " Statement                                                                                                           | Expected                ",
            " List<String> a = new ArrayList<String>();                                                                           | <String>                ",
            " List<String> a = new ArrayList<String>(strings);                                                                    | <String>                ",
            " List<String> a = new java.util.ArrayList<String>();                                                                 | <String>                ",
            " List<String> a = new ArrayList<java.lang.String>();                                                                 | <String>                ",
            " List<String> a; a = new ArrayList<String>();                                                                        | <String>                ",
            " this.field = new HashMap<String, List<Integer>>();                                                                  | <String, List<Integer>> ",
            " List<List<String>> a = new ArrayList<List<String>>();                                                               | <List<String>>          ",
            " List<Class<?>> a = new ArrayList<Class<?>>();                                                                       | <Class<?>>              ",
            " List<int[]> a = new ArrayList<int[]>();                                                                             | <int[]>                 ",
            " List<T> a = new ArrayList<T>();                                                                                     | <T>                     ",
            " Map.Entry<String, Integer> a = new AbstractMap.SimpleEntry<String, Integer>(\"\", 1);                               | <String, Integer>       ",
            " Queue<int[]> a = new PriorityQueue<int[]>((x, y) -> x[0] - y[0]);                                                   | <int[]>                 ",
            " Comparator<String> a = new Comparator<String>() { @Override public int compare(String x, String y) { return 0; } }; | <String>                ",
            " List<String> a = new ArrayList<String>(null);                                                                       | <String>                ",
            " List<String> a = new ArrayList<String>(10);                                                                         | <String>                ",
            // the diamond operator would change the type (or not compile):
            " Set<Number> a = new TreeSet<Number>(numbers);                                                                       |                         ",
            " Map<Object, Object> a = new TreeMap<Object, Object>(new TreeMap<Integer, Object>());                                |                         ",
            " Overloaded<Object> a = new Overloaded<Object>(strings);                                                             |                         ",
            " List<String> a = new ArrayList<String>(raw);                                                                        |                         ",
            " var a = new ArrayList<String>();                                                                                    |                         ",
            " Object a = new ArrayList<String>();                                                                                 |                         ",
            " List<?> a = new ArrayList<String>();                                                                                |                         ",
            " List<? extends Number> a = new ArrayList<Integer>();                                                                |                         ",
            " List<String> a = (List<String>) new ArrayList<String>();                                                            |                         ",
            " new ArrayList<String>().add(\"\");                                                                                  |                         ",
            " List<String> a = new Unrelated<String>();                                                                           |                         ",
            " Swapped<String, String> a = new SwappedChild<String, String>();                                                     |                         ",
            " List<String> a = new ArrayList<String>() { public void other() {} };                                                |                         ",
            " Generic<String> a = new <Integer>Generic<String>(1);                                                                |                         ",
            // there is nothing to remove:
            " List<String> a = new ArrayList<>();                                                                                 |                         ",
            " List<String> a = new ArrayList();                                                                                   |                         ",
            " Object a = new Object();                                                                                            |                         ",
            // not supported:
            " strings.addAll(new ArrayList<String>());                                                                            |                         ",
            " Supplier<List<String>> a = () -> { return new ArrayList<String>(); };                                               |                         ",
        }
    )
    void testStatements(String statement, String expected) throws LinterException, IOException {
        this.assertReported(
            """
                import java.util.*;
                import java.util.function.Supplier;

                public class Test<T> {
                    private Map<String, List<Integer>> field;

                    void test(List<String> strings, SortedSet<Integer> numbers, List raw) {
                        %s
                    }
                }

                class Unrelated<T> extends ArrayList<String> {}
                class Swapped<A, B> {}
                class SwappedChild<A, B> extends Swapped<B, A> {}
                class Generic<T> { <U> Generic(U value) {} }
                class Overloaded<T> { Overloaded(T value) {} Overloaded(Collection<T> values) {} }
                """.formatted(statement),
            expected == null ? new String[0] : new String[] {expected}
        );
    }

    @Test
    void testField() throws LinterException, IOException {
        this.assertReported(
            """
                import java.util.ArrayList;
                import java.util.List;

                public class Test {
                    private static final List<String> VALUES = new ArrayList<String>();
                    private final List<Integer> numbers = new ArrayList<Integer>();
                }
                """,
            "<String>",
            "<Integer>"
        );
    }

    @Test
    @Disabled("Would require checking which constructors accept the arguments, which is not worth it for the few cases")
    void testArgumentWithOtherTypeArguments() throws LinterException, IOException {
        this.assertReported(
            """
                import java.util.*;

                public class Test {
                    enum Day { MONDAY }

                    void test(List<String> strings, Comparator<String> comparator) {
                        List<Object> a = new ArrayList<Object>(strings);
                        Map<String, Integer> b = new TreeMap<String, Integer>(comparator);
                        Map<Day, String> c = new EnumMap<Day, String>(Day.class);
                    }
                }
                """,
            "<Object>",
            "<String, Integer>",
            "<Day, String>"
        );
    }
}
