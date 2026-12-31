package de.firemage.autograder.core.check.oop;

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

class TestParameterGroupShouldBeClass extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.PARAMETER_GROUP_SHOULD_BE_CLASS
    );

    private void assertEqualsParameterGroup(Problem problem, String parameters, String methods) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "parameter-group-should-be-class",
                Map.of(
                    "parameters", parameters,
                    "methods", methods
                )
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testParametersPassedToThreeMethods() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkDiagonal(int row, int column, char symbol) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "row, column, symbol", "checkRow, checkColumn, checkDiagonal");

        problems.assertExhausted();
    }

    @Test
    void testMethodsInTwoClasses() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Board",
                    """
                    public class Board {
                        public boolean checkRow(int row, int column, char symbol) {
                            return false;
                        }
                    }
                    """
                ),
                Map.entry(
                    "Game",
                    """
                    public class Game {
                        public boolean checkColumn(int row, int column, char symbol) {
                            return false;
                        }

                        public boolean checkDiagonal(int row, int column, char symbol) {
                            return false;
                        }

                        public static void main(String[] args) {}
                    }
                    """
                )
            )
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "row, column, symbol", "checkRow, checkColumn, checkDiagonal");

        problems.assertExhausted();
    }

    @Test
    void testOverlappingGroupsAreReportedOnce() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public void addAgent(String name, String address, int id, int rate) {}

                    public void addMailman(String name, String address, int id, int rate, boolean active) {}

                    public void addCustomer(String name, int id, String address) {}

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "name, address, id", "addAgent, addMailman, addCustomer");

        problems.assertExhausted();
    }

    @Test
    void testTwoSeparateGroups() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkDiagonal(int row, int column, char symbol) {
                        return false;
                    }

                    public void printItem(String title, int price, int amount) {}

                    public void sellItem(String title, int price, int amount) {}

                    public void restockItem(String title, int price, int amount) {}

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "row, column, symbol", "checkRow, checkColumn, checkDiagonal");
        assertEqualsParameterGroup(problems.next(), "title, price, amount", "printItem, sellItem, restockItem");

        problems.assertExhausted();
    }

    @Test
    void testAdditionalParameterOfOtherType() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column, char symbol, Player player) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column, char symbol, Player player) {
                        return false;
                    }

                    public boolean checkDiagonal(int row, int column, char symbol, Player player) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }

                class Player {
                    private int score;

                    void addScore(int points) {
                        score += points;
                    }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "row, column, symbol", "checkRow, checkColumn, checkDiagonal");

        problems.assertExhausted();
    }

    @Test
    void testTwoParametersAreNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column) {
                        return false;
                    }

                    public boolean checkDiagonal(int row, int column) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testTwoMethodsAreNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column, char symbol) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testOverloadsWithSameNameAreNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean check(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean check(int row, int column, char symbol, int size) {
                        return false;
                    }

                    public boolean check(int row, int column, char symbol, String label) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testSameNamesOtherTypesAreNotReported() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkColumn(long row, long column, char symbol) {
                        return false;
                    }

                    public boolean checkDiagonal(String row, String column, char symbol) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testOverridingMethodIsNotCounted() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceStrings(
            Map.ofEntries(
                Map.entry(
                    "Base",
                    """
                    public class Base {
                        public boolean checkRow(int a, int b, char c) {
                            return false;
                        }

                        public boolean checkColumn(int row, int column, char symbol) {
                            return false;
                        }

                        public boolean checkDiagonal(int row, int column, char symbol) {
                            return false;
                        }
                    }
                    """
                ),
                Map.entry(
                    "Child",
                    """
                    public class Child extends Base {
                        @Override
                        public boolean checkRow(int row, int column, char symbol) {
                            return true;
                        }
                    }
                    """
                )
            )
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testFinalAndCommentsDoNotSeparateParameters() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public boolean checkRow(final int row, final int column, final char symbol) {
                        return false;
                    }

                    public boolean checkColumn(int row, int column, char symbol) {
                        return false;
                    }

                    public boolean checkDiagonal(int row, /* the column */ int column, char symbol) {
                        return false;
                    }

                    public static void main(String[] args) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterGroup(problems.next(), "row, column, symbol", "checkRow, checkColumn, checkDiagonal");

        problems.assertExhausted();
    }
}
