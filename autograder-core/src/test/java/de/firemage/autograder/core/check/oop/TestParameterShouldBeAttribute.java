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

class TestParameterShouldBeAttribute extends AbstractCheckTest {
    private static final List<ProblemType> PROBLEM_TYPES = List.of(
        ProblemType.PARAMETER_SHOULD_BE_ATTRIBUTE
    );

    private void assertEqualsParameterShouldBeAttribute(Problem problem, String name, int count) {
        assertEquals(
            this.linter.translateMessage(new LocalizedMessage(
                "parameter-should-be-attribute",
                Map.of(
                    "name", name,
                    "count", count
                )
            )),
            this.linter.translateMessage(problem.getExplanation())
        );
    }

    @Test
    void testStaticMethodsWithSameObject() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        String input = "a";
                        handleShow(game, input);
                        handlePick(game, input);
                        handleStart(game);
                    }

                    private static void handleShow(Game game, String input) {}
                    private static void handlePick(Game game, String input) {}
                    private static void handleDiscard(Game game, String input) {}
                    private static void handleStart(Game game, String... lines) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterShouldBeAttribute(problems.next(), "game", 4);

        problems.assertExhausted();
    }

    @Test
    void testInstanceMethodsPassOnToEachOther() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        new Test().handleShow(game);
                    }

                    void handleShow(Game game) { handlePick(game); }
                    void handlePick(Game game) { handleDiscard(game); }
                    void handleDiscard(Game game) { handleStart(game); }
                    void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterShouldBeAttribute(problems.next(), "game", 4);

        problems.assertExhausted();
    }

    @Test
    void testFieldAsSource() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    private static final Game GAME = new Game();

                    public void run() {
                        handleShow(GAME);
                        handlePick(GAME);
                        handleDiscard(GAME);
                        handleStart(GAME);
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterShouldBeAttribute(problems.next(), "game", 4);

        problems.assertExhausted();
    }

    @Test
    void testThreeMethods() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        handleShow(game);
                        handlePick(game);
                        handleDiscard(game);
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testImmutableTypeAndOneDimensionalArray() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        String input = new String("a");
                        String[] names = new String[3];
                        handleShow(input, names);
                        handlePick(input, names);
                        handleDiscard(input, names);
                        handleStart(input, names);
                    }

                    private static void handleShow(String input, String[] names) {}
                    private static void handlePick(String input, String[] names) {}
                    private static void handleDiscard(String input, String[] names) {}
                    private static void handleStart(String input, String[] names) {}
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testTwoDimensionalArray() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        char[][] board = new char[3][3];
                        show(board);
                        pick(board);
                        discard(board);
                        start(board);
                    }

                    private static void show(char[][] board) {}
                    private static void pick(char[][] board) {}
                    private static void discard(char[][] board) {}
                    private static void start(char[][] board) {}
                }
                """
        ), PROBLEM_TYPES);

        assertEqualsParameterShouldBeAttribute(problems.next(), "board", 4);

        problems.assertExhausted();
    }

    @Test
    void testReassignedVariable() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        handleShow(game);
                        game = new Game();
                        handlePick(game);
                        handleDiscard(game);
                        handleStart(game);
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testVariableInLoop() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        for (int turn = 0; turn < 2; turn++) {
                            Game game = new Game();
                            handleShow(game);
                            handlePick(game);
                            handleDiscard(game);
                            handleStart(game);
                        }
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testValueFromGetter() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = getGame();
                        handleShow(game);
                        handlePick(game);
                        handleDiscard(game);
                        handleStart(game);
                    }

                    private static Game getGame() { return new Game(); }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testFieldOfOtherObject() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game red = new Game();
                        Game blue = new Game();
                        show(red.board);
                        pick(red.board);
                        print(blue.board);
                        start(blue.board);
                    }

                    private static void show(char[][] board) {}
                    private static void pick(char[][] board) {}
                    private static void print(char[][] board) {}
                    private static void start(char[][] board) {}
                }

                class Game {
                    char[][] board = new char[3][3];
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testTwoDifferentVariables() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game first = new Game();
                        Game second = new Game();
                        handleShow(first);
                        handlePick(second);
                        handleDiscard(first);
                        handleStart(second);
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testOverridingMethodIsNotCounted() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test extends Base {
                    public static void main(String[] args) {
                        Game game = new Game();
                        Test test = new Test();
                        test.handleShow(game);
                        test.handlePick(game);
                        test.handleDiscard(game);
                    }

                    void handleShow(Game game) {}
                    void handlePick(Game game) {}
                    void handleDiscard(Game game) {}

                    @Override
                    void handleStart(Game game) {}
                }

                abstract class Base {
                    abstract void handleStart(Game game);
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testStaticHelperClass() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        GameHelper.handleShow(game);
                        GameHelper.handlePick(game);
                    }
                }

                class GameHelper {
                    static void handleShow(Game game) {}
                    static void handlePick(Game game) {}
                    static void handleDiscard(Game game) {}
                    static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testMethodReference() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "Test",
            """
                import java.util.function.Consumer;

                public class Test {
                    public static void main(String[] args) {
                        Game game = new Game();
                        Consumer<Game> show = Test::handleShow;
                        handlePick(game);
                        handleDiscard(game);
                        handleStart(game);
                    }

                    private static void handleShow(Game game) {}
                    private static void handlePick(Game game) {}
                    private static void handleDiscard(Game game) {}
                    private static void handleStart(Game game) {}
                }

                class Game {
                    private int turn;

                    void nextTurn() { turn++; }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }

    @Test
    void testStringBuilder() throws IOException, LinterException {
        ProblemIterator problems = this.checkIterator(StringSourceInfo.fromSourceString(
            "TaskFormatter",
            """
                public class TaskFormatter {
                    public String format(String name) {
                        StringBuilder builder = new StringBuilder();
                        appendIndent(builder);
                        appendName(builder, name);
                        appendTags(builder);
                        appendDate(builder);
                        return builder.toString();
                    }

                    private void appendIndent(StringBuilder builder) { builder.append(" "); }
                    private void appendName(StringBuilder builder, String name) { builder.append(name); }
                    private void appendTags(StringBuilder builder) { builder.append("tags"); }
                    private void appendDate(StringBuilder builder) { builder.append("date"); }
                }
                """
        ), PROBLEM_TYPES);

        problems.assertExhausted();
    }
}
