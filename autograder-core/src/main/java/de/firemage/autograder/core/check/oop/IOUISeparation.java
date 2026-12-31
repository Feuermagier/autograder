package de.firemage.autograder.core.check.oop;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.CoreUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.MethodUtil;
import de.firemage.autograder.core.integrated.TypeUtil;
import de.firemage.autograder.core.integrated.UsesFinder;
import spoon.reflect.CtModel;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtPackage;
import spoon.reflect.declaration.CtType;
import spoon.reflect.factory.Factory;
import spoon.reflect.path.CtRole;

import java.io.Console;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.stream.Stream;

@ExecutableCheck(reportedProblems = { ProblemType.UI_INPUT_SEPARATION, ProblemType.UI_OUTPUT_SEPARATION })
public class IOUISeparation extends IntegratedCheck {
    // The source start is only unique within one file, so the file is compared first.
    private static final Comparator<CtElement> SOURCE_ORDER = Comparator
        .comparing((CtElement ctElement) -> ctElement.getPosition().getFile().getPath())
        .thenComparingInt(ctElement -> ctElement.getPosition().getSourceStart());

    private static boolean isCalledOn(CtElement use) {
        return use.getRoleInParent() == CtRole.TARGET;
    }

    // System.in.read() reads the stream, but new View(System.in) only passes it on.
    private static boolean isInputStreamRead(CtElement use) {
        return isCalledOn(use)
            || use.getParent() instanceof CtConstructorCall<?> ctConstructorCall
            && TypeUtil.isTypeEqualTo(ctConstructorCall.getType(), InputStreamReader.class);
    }

    private static Stream<CtElement> findInputUses(Factory factory) {
        List<CtExecutable<?>> ctExecutables = new ArrayList<>(factory.Type().get(IO.class).getMethodsByName("readln"));
        ctExecutables.addAll(factory.Type().get(Scanner.class).getMethods());
        ctExecutables.addAll(factory.Type().get(Console.class).getMethods().stream()
            .filter(ctMethod -> ctMethod.getSimpleName().startsWith("read"))
            .toList());

        return Stream.concat(
            UsesFinder.variableUses(factory.Type().get(System.class).getField("in"))
                .filter(IOUISeparation::isInputStreamRead),
            ctExecutables.stream().flatMap(UsesFinder::executableUses)
        );
    }

    private static Stream<CtElement> findOutputUses(Factory factory) {
        CtType<IO> ctIO = factory.Type().get(IO.class);
        List<CtExecutable<?>> ctExecutables = new ArrayList<>(ctIO.getMethodsByName("print"));
        ctExecutables.addAll(ctIO.getMethodsByName("println"));
        // readln with a prompt prints the prompt
        ctExecutables.addAll(ctIO.getMethodsByName("readln").stream()
            .filter(ctMethod -> !ctMethod.getParameters().isEmpty())
            .toList());

        CtType<System> ctSystem = factory.Type().get(System.class);
        return Stream.concat(
            Stream.of(ctSystem.getField("out"), ctSystem.getField("err"))
                .flatMap(ctField -> UsesFinder.variableUses(ctField).filter(IOUISeparation::isCalledOn)),
            ctExecutables.stream().flatMap(UsesFinder::executableUses)
        );
    }

    private static boolean isAllowedLocation(boolean requireSameClass, List<? extends CtElement> uses) {
        if (uses.isEmpty()) {
            return true;
        }

        CtElement firstElement = uses.get(0);
        CtElement commonParent = ElementUtil.findCommonParent(firstElement, uses.subList(1, uses.size()));

        CtModel ctModel = commonParent.getFactory().getModel();

        // check if they share a parent class
        if (requireSameClass) {
            return getThisOrParent(commonParent, CtType.class) != null;
        }

        CtPackage commonPackage = getThisOrParent(commonParent, CtPackage.class);

        // when two elements do not share a parent (i.e. classes are in different packages) their common parent is the root package.
        //
        // the problem is that classes can be in the root package and then have the root package as their parent.
        if (ctModel.getRootPackage().equals(commonPackage)) {
            for (CtElement ctElement : uses) {
                // parent should never be null, because the parent of all elements is the root package
                CtPackage parent = getThisOrParent(ctElement, CtPackage.class);

                if (!ctModel.getRootPackage().equals(parent)) {
                    return false;
                }
            }

            return true;
        }

        return true;
    }

    @SuppressWarnings("unchecked")
    private static <P extends CtElement> P getThisOrParent(CtElement ctElement, Class<P> parentType) {
        if (parentType.isInstance(ctElement)) {
            return (P) ctElement;
        }

        return ctElement.getParent(parentType);
    }

    private static CtElement findViolation(List<? extends CtElement> ctElements, boolean requireSameClass) {
        CtElement firstElement = ctElements.get(0);
        for (CtElement ctElement : ctElements) {
            if (!isAllowedLocation(requireSameClass, List.of(firstElement, ctElement))) {
                return ctElement;
            }
        }

        throw new IllegalStateException("No violation found");
    }

    private boolean notInMainClass(CtElement ctElement) {
        CtType<?> type = getThisOrParent(ctElement, CtType.class);

        if (type != null && type.getDeclaringType() != null) {
            type = type.getDeclaringType();
        }

        return type == null || type.getMethods().stream().noneMatch(MethodUtil::isMainMethodCandidate);
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        CtModel ctModel = staticAnalysis.getModel();

        // Check if all types are in one package. If they are, all io/ui should be in one class, otherwise in one package.
        boolean requireSameClass = true;
        CtPackage currentPackage = null;
        for (CtType<?> ctType : ctModel.getAllTypes()) {
            if (currentPackage == null) {
                currentPackage = ctType.getPackage();
            }

            if (!ctType.getPackage().equals(currentPackage)) {
                // found a class in a different package => the invocations must only be in the same package
                requireSameClass = false;
                break;
            }
        }

        Factory factory = staticAnalysis.getFactory();
        List<CtElement> inputUses = findInputUses(factory)
            .filter(this::notInMainClass)
            .sorted(SOURCE_ORDER)
            .toList();
        List<CtElement> outputUses = findOutputUses(factory)
            .filter(this::notInMainClass)
            .sorted(SOURCE_ORDER)
            .toList();

        if (!isAllowedLocation(requireSameClass, inputUses)) {
            this.addLocalProblem(
                findViolation(inputUses, requireSameClass),
                new LocalizedMessage(
                    "ui-input-separation",
                    Map.of(
                        "first",
                        CoreUtil.formatSourcePosition(inputUses.get(0).getPosition())
                    )
                ),
                ProblemType.UI_INPUT_SEPARATION
            );
        }

        if (!isAllowedLocation(requireSameClass, outputUses)) {
            this.addLocalProblem(
                findViolation(outputUses, requireSameClass),
                new LocalizedMessage(
                    "ui-output-separation",
                    Map.of(
                        "first",
                        CoreUtil.formatSourcePosition(outputUses.get(0).getPosition())
                    )
                ),
                ProblemType.UI_OUTPUT_SEPARATION
            );
        }
    }
}
