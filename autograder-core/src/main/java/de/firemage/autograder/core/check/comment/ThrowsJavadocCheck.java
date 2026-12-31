package de.firemage.autograder.core.check.comment;

import de.firemage.autograder.core.LocalizedMessage;
import de.firemage.autograder.core.ProblemType;
import de.firemage.autograder.core.check.ExecutableCheck;
import de.firemage.autograder.core.integrated.ElementUtil;
import de.firemage.autograder.core.integrated.IntegratedCheck;
import de.firemage.autograder.core.integrated.StaticAnalysis;
import spoon.reflect.code.CtCase;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtJavaDoc;
import spoon.reflect.code.CtJavaDocTag;
import spoon.reflect.code.CtThrow;
import spoon.reflect.declaration.CtConstructor;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.CtScanner;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@ExecutableCheck(reportedProblems = {ProblemType.JAVADOC_UNDOCUMENTED_THROWS})
public class ThrowsJavadocCheck extends IntegratedCheck {
    private void checkCtExecutable(CtExecutable<?> ctExecutable) {
        Optional<CtJavaDoc> doc = ElementUtil.getJavadoc(ctExecutable);
        if (doc.isEmpty()) {
            return;
        }

        CtJavaDoc ctJavaDoc = doc.get();

        List<CtTypeReference<?>> documentedTypes = ElementUtil.getDocumentedExceptions(ctJavaDoc);
        // the javadoc parser fails on some invalid comments, then only the written names are known
        Set<String> documentedNames = ctJavaDoc.getTags().stream()
                .filter(tag -> (tag.getType() == CtJavaDocTag.TagType.THROWS || tag.getType() == CtJavaDocTag.TagType.EXCEPTION) && tag.getParam() != null)
                .map(CtJavaDocTag::getParam)
                .collect(Collectors.toSet());

        List<CtThrow> ctThrows = ctExecutable.filterChildren(CtThrow.class::isInstance)
                .map(CtThrow.class::cast).list();
        for (CtThrow ctThrow : ctThrows) {
            CtCase<?> ctParentCase = ctThrow.getParent(CtCase.class);
            // skip default cases in switch statements
            if (ctParentCase != null && ctParentCase.getCaseExpressions().isEmpty()) {
                continue;
            }

            if (ctThrow.getThrownExpression() instanceof CtConstructorCall<?> ctConstructorCall
                && ElementUtil.escapes(ctThrow, ctExecutable)) {
                CtTypeReference<?> thrownType = ctConstructorCall.getType();
                String name = thrownType.getSimpleName();

                if (!documentedNames.contains(name)
                    && documentedTypes.stream().noneMatch(thrownType::isSubtypeOf)) {
                    addLocalProblem(
                            ctThrow,
                            new LocalizedMessage("javadoc-undocumented-throws", Map.of("exp", name)),
                            ProblemType.JAVADOC_UNDOCUMENTED_THROWS
                    );
                }
            }
        }
    }

    @Override
    protected void check(StaticAnalysis staticAnalysis) {
        staticAnalysis.getModel().getRootPackage().accept(new CtScanner() {
            @Override
            public <T> void visitCtMethod(CtMethod<T> ctMethod) {
                if (ctMethod.isPrivate() || !ctMethod.getPosition().isValidPosition()) return;

                checkCtExecutable(ctMethod);

                super.visitCtMethod(ctMethod);
            }

            @Override
            public <T> void visitCtConstructor(CtConstructor<T> ctConstructor) {
                if (ctConstructor.isPrivate() || !ctConstructor.getPosition().isValidPosition()) return;

                checkCtExecutable(ctConstructor);

                super.visitCtConstructor(ctConstructor);
            }
        });
    }
}
