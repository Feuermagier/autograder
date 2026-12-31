package de.firemage.autograder.core.check.complexity;

import de.firemage.autograder.api.LinterException;
import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.Problem;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.AbstractCheckTest;
import de.firemage.autograder.core.file.StringSourceInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestRedundantReturnCheck extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.REDUNDANT_VOID_RETURN
    );

    void assertRedundantReturn(Problem problem) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "redundant-return"
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testRedundantReturnEndVoidMethod() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Example",
                    """
                        public class Example {
                            void foo() {
                                return;
                            }
                        }
                        """
                )
            )
        ), PROBLEM_TYPES);

        assertRedundantReturn(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testNotRedundantReturnControlFlow() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Example",
                    """
                        public class Example {
                            void foo(int a) {
                                if (a > 0) {
                                    return;
                                }
                                
                                System.out.println("a is not positive");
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
            " Statement                                                                        | Redundant ",
            " foo(); return;                                                                   | true      ",
            " if (a > 0) { return; }                                                           | true      ",
            " if (a > 0) return;                                                               | true      ",
            " if (a > 0) { foo(); return; }                                                    | true      ",
            " if (a > 0) { foo(); } else { return; }                                           | true      ",
            " try { foo(); return; } catch (RuntimeException e) { foo(); }                     | true      ",
            " try { foo(); } catch (RuntimeException e) { return; }                            | true      ",
            " try { return; } finally { foo(); }                                               | true      ",
            " synchronized (this) { return; }                                                  | true      ",
            " { foo(); return; }                                                               | true      ",
            " switch (a) { case 1: foo(); break; default: return; }                            | true      ",
            " switch (a) { case 1 -> { foo(); return; } default -> foo(); }                    | true      ",
            " Runnable r = () -> { foo(); return; };                                           | true      ",
            // the return prevents other code from being executed:
            " if (a > 0) { return; } foo();                                                    | false     ",
            " if (a > 0) return; foo();                                                        | false     ",
            " try { return; } catch (RuntimeException e) { foo(); } foo();                     | false     ",
            " switch (a) { case 1: return; default: foo(); }                                   | false     ",
            " switch (a) { case 1 -> { return; } default -> foo(); } foo();                    | false     ",
            " while (a > 0) { return; }                                                        | false     ",
            " do { return; } while (a > 0);                                                    | false     ",
            " for (int i = 0; i < a; i++) { if (i > 5) { return; } }                           | false     ",
            " for (int i : new int[] {a}) { return; }                                          | false     ",
            // the return discards exceptions:
            " try { foo(); } finally { return; }                                               | false     ",
            " try { foo(); } finally { try { return; } catch (RuntimeException e) { foo(); } } | false     ",
            // a value is returned:
            " Supplier<Integer> s = () -> { return 1; };                                       | false     ",
            " Supplier<Integer> s = () -> 1;                                                   | false     ",
            " foo();                                                                           | false     ",
        }
    )
    void testStatements(String statement, boolean isRedundant) throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.function.Supplier;

                public class Test {
                    void foo() {}

                    void test(int a) {
                        %s
                    }
                }
                """.formatted(statement)
        ), PROBLEM_TYPES);

        if (isRedundant) {
            assertRedundantReturn(problems.next());
        }

        problems.assertExhausted();
    }

    @Test
    void testConstructorAndNestedTypes() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    Test() {
                        return; /*# not ok #*/
                    }

                    void test() {
                        new Object() {
                            void bar() {
                                return; /*# not ok #*/
                            }
                        };

                        System.out.println();
                    }

                    record Point(int x, int y) {
                        Point(int x) {
                            this(x, 0);
                            return; /*# not ok #*/
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertRedundantReturn(problems.next());
        assertRedundantReturn(problems.next());
        assertRedundantReturn(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testCommentAfterReturn() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    void afterReturn() {
                        System.out.println();
                        return; /*# not ok #*/
                        // some comment
                    }

                    void afterIf(int a) {
                        if (a > 0) {
                            return; /*# not ok #*/
                        }
                        // System.out.println();
                    }

                    void required(int a) {
                        if (a > 0) {
                            return; /*# ok #*/
                        }
                        // some comment
                        System.out.println();
                        // some comment
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertRedundantReturn(problems.next());
        assertRedundantReturn(problems.next());

        problems.assertExhausted();
    }

    @Test
    void testMultipleReturns() throws LinterException, IOException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    void test(int a) {
                        if (a > 0) {
                            return; /*# not ok #*/
                        } else if (a < 0) {
                            return; /*# not ok #*/
                        } else {
                            return; /*# not ok #*/
                        }
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertRedundantReturn(problems.next());
        assertRedundantReturn(problems.next());
        assertRedundantReturn(problems.next());

        problems.assertExhausted();
    }
}
