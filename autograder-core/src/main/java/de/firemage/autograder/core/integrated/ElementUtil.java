package de.firemage.autograder.core.integrated;

import spoon.javadoc.api.StandardJavadocTagType;
import spoon.javadoc.api.elements.JavadocBlockTag;
import spoon.javadoc.api.elements.JavadocElement;
import spoon.javadoc.api.elements.JavadocReference;
import spoon.javadoc.api.parsing.JavadocParser;
import spoon.processing.FactoryAccessor;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtExecutableReferenceExpression;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtJavaDoc;
import spoon.reflect.code.CtNewClass;
import spoon.reflect.code.CtThrow;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtTryWithResource;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtPackage;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.CtScanner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

public final class ElementUtil {
    // The source start is only unique within one file, so the file is compared first.
    public static final Comparator<CtElement> SOURCE_ORDER = Comparator
        .comparing((CtElement ctElement) -> ctElement.getPosition().getFile().getPath())
        .thenComparingInt(ctElement -> ctElement.getPosition().getSourceStart());

    private ElementUtil() {
    }


    /**
     * Whether the thrown exception leaves the scope, which is an executable or the body of a try statement. It does not
     * leave the scope if it is caught in between or thrown in another executable, like a lambda.
     *
     * @param statement the throw statement inside the scope
     * @param scope the executable or try statement to leave
     * @return true if the exception leaves the scope
     */
    public static boolean escapes(CtThrow statement, CtElement scope) {
        CtTypeReference<?> thrownType = ExpressionUtil.getExpressionType(statement.getThrownExpression());
        CtElement child = statement;
        for (CtElement parent : parents(statement)) {
            if (parent == scope || parent instanceof CtExecutable<?>) {
                return parent == scope;
            }
            // A try's handlers only catch exceptions from its body, including nested blocks.
            if (parent instanceof CtTry tryStatement && child == tryStatement.getBody()
                && tryStatement.getCatchers().stream()
                    .map(CtCatch::getParameter)
                    .map(CtCatchVariable::getMultiTypes)
                    .flatMap(List::stream)
                    .anyMatch(thrownType::isSubtypeOf)) {
                return false;
            }
            child = parent;
        }
        return false;
    }

    /**
     * Returns the types thrown by the element. These are the types of its throw statements and the types declared by
     * the executables it uses. Types that a try statement in the element catches do not count, unless they are thrown
     * again by one of its catch blocks or its finally block.
     *
     * @param ctElement the element to search, it is included in the search
     * @return the thrown types, which might contain duplicates
     */
    public static List<CtTypeReference<?>> getThrownTypes(CtElement ctElement) {
        List<CtTypeReference<?>> thrownExceptions = new ArrayList<>();
        ctElement.accept(new CtScanner() {
            @Override
            public void visitCtThrow(CtThrow ctThrow) {
                thrownExceptions.add(ExpressionUtil.getExpressionType(ctThrow.getThrownExpression()));
                super.visitCtThrow(ctThrow);
            }

            @Override
            public void visitCtTry(CtTry ctTry) {
                this.scanTry(ctTry, List.of());
            }

            @Override
            public void visitCtTryWithResource(CtTryWithResource ctTryWithResource) {
                this.scanTry(ctTryWithResource, ctTryWithResource.getResources());
            }

            // the resources and the body are caught by the catch blocks, the catch blocks and the finally block are not
            private void scanTry(CtTry ctTry, List<? extends CtElement> resources) {
                int bodyStart = thrownExceptions.size();
                this.scan(resources);
                this.scan(ctTry.getBody());
                List<CtTypeReference<?>> caughtTypes = ctTry.getCatchers()
                    .stream()
                    .map(CtCatch::getParameter)
                    .map(CtCatchVariable::getMultiTypes)
                    .flatMap(List::stream)
                    .toList();
                thrownExceptions.subList(bodyStart, thrownExceptions.size())
                    .removeIf(thrownType -> caughtTypes.stream().anyMatch(thrownType::isSubtypeOf));
                this.scan(ctTry.getCatchers());
                this.scan(ctTry.getFinalizer());
            }

            private <T> void recordExecutableReference(CtExecutableReference<?> ctExecutableReference) {
                var executable = MethodUtil.getExecutableDeclaration(ctExecutableReference);
                if (executable != null) {
                    thrownExceptions.addAll(executable.getThrownTypes());
                }
            }

            @Override
            public <T> void visitCtInvocation(CtInvocation<T> invocation) {
                this.recordExecutableReference(invocation.getExecutable());
                super.visitCtInvocation(invocation);
            }

            @Override
            public <T> void visitCtConstructorCall(CtConstructorCall<T> ctConstructorCall) {
                this.recordExecutableReference(ctConstructorCall.getExecutable());
                super.visitCtConstructorCall(ctConstructorCall);
            }

            @Override
            public <T> void visitCtNewClass(CtNewClass<T> ctNewClass) {
                this.recordExecutableReference(ctNewClass.getExecutable());
                super.visitCtNewClass(ctNewClass);
            }

            @Override
            public <T, E extends CtExpression<?>> void visitCtExecutableReferenceExpression(CtExecutableReferenceExpression<T, E> expression) {
                this.recordExecutableReference(expression.getExecutable());
                super.visitCtExecutableReferenceExpression(expression);
            }
        });

        return thrownExceptions;
    }

    public static boolean isAnyNestedOrSame(CtElement ctElement, Set<? extends CtElement> potentialParents) {
        // CtElement::hasParent will recursively call itself until it reaches the root
        // => inefficient and might cause a stack overflow

        if (potentialParents.contains(ctElement)) {
            return true;
        }

        for (CtElement parent : parents(ctElement)) {
            if (potentialParents.contains(parent)) {
                return true;
            }
        }

        return false;
    }

    public static CtPackage getRootPackage(FactoryAccessor element) {
        return element.getFactory().getModel().getRootPackage();
    }

    public static boolean isNestedOrSame(CtElement element, CtElement parent) {
        Set<CtElement> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.add(parent);

        return element == parent || ElementUtil.isAnyNestedOrSame(element, set);
    }

    /**
     * Returns an iterable over all parents of the given element.
     *
     * @param ctElement the element to get the parents of
     * @return an iterable over all parents, the given element is not included
     */
    public static Iterable<CtElement> parents(CtElement ctElement) {
        return () -> new Iterator<>() {
            private CtElement current = ctElement;

            @Override
            public boolean hasNext() {
                return this.current.isParentInitialized();
            }

            @Override
            public CtElement next() throws NoSuchElementException {
                if (!this.hasNext()) {
                    throw new NoSuchElementException("No more parents");
                }

                CtElement result = this.current.getParent();
                this.current = result;
                return result;
            }
        };
    }

    public static <P extends CtElement> P getParentOrSelf(CtElement element, Class<P> parentType) {
        Objects.requireNonNull(element);
        if (parentType.isAssignableFrom(element.getClass())) {
            return (P) element;
        }
        return element.getParent(parentType);
    }

    public static int getParameterIndex(CtParameter<?> parameter, CtExecutable<?> executable) {
        for (int i = 0; i < executable.getParameters().size(); i++) {
            if (executable.getParameters().get(i) == parameter) {
                return i;
            }
        }
        throw new IllegalArgumentException("Parameter not found in executable");
    }

    public static Optional<CtJavaDoc> getJavadoc(CtElement element) {
        if (element.getComments().isEmpty() || !(element.getComments().get(0) instanceof CtJavaDoc)) {
            // TODO lookup inherited javadoc
            return Optional.empty();
        } else {
            return Optional.of(element.getComments().get(0).asJavaDoc());
        }
    }

    public static List<JavadocElement> parseJavadoc(CtJavaDoc javadoc) {
        try {
            String raw = javadoc.getRawContent();
            // Virtual source files can have a modeled comment without original source text.
            return new JavadocParser(raw.isBlank() ? javadoc.toString() : raw, javadoc.getParent()).parse();
        } catch (AssertionError e) {
            // the javadoc parser did throw an assertion error on javadoc that was not valid, but the code did compile,
            // so this is caught here to prevent the whole thing from crashing;
            //
            // The javadoc in question was:  "/**\n     * @param length the {@param string} and {@param value}.\n     */"
            return List.of();
        }
    }

    /**
     * Returns the types of the throws and exception tags. Types that javadoc can not resolve are left out.
     *
     * @param javadoc the javadoc to search
     * @return the documented exception types
     */
    public static List<CtTypeReference<?>> getDocumentedExceptions(CtJavaDoc javadoc) {
        List<CtTypeReference<?>> exceptions = new ArrayList<>();
        for (JavadocElement element : parseJavadoc(javadoc)) {
            if (element instanceof JavadocBlockTag tag
                && (tag.getTagType() == StandardJavadocTagType.THROWS || tag.getTagType() == StandardJavadocTagType.EXCEPTION)
                && tag.getArgument(JavadocReference.class).map(JavadocReference::getReference).orElse(null)
                    instanceof CtTypeReference<?> exception) {
                exceptions.add(exception);
            }
        }
        return exceptions;
    }

    private record IdentityKey<T>(T value) {
        public static <T> IdentityKey<T> of(T value) {
            return new IdentityKey<>(value);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this.value);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (obj == null || this.getClass() != obj.getClass()) {
                return false;
            }
            IdentityKey<?> that = (IdentityKey<?>) obj;
            return this.value == that.value();
        }
    }

    private static <T, E> HashSet<T> newHashSet(Iterator<? extends E> elements, Function<E, ? extends T> mapper) {
        HashSet<T> set = new HashSet<>();
        for (; elements.hasNext(); set.add(mapper.apply(elements.next())));
        return set;
    }
    /**
     * Finds the closest common parent of the given elements.
     *
     * @param firstElement the first element to find the common parent of
     * @param others any amount of other elements to find the common parent of
     * @return the closest common parent of the given elements or the firstElement itself if others is empty
     */
    public static CtElement findCommonParent(CtElement firstElement, Iterable<? extends CtElement> others) {
        // CtElement::hasParent will recursively call itself until it reaches the root
        // => inefficient and might cause a stack overflow

        // add all parents of the firstElement to a set sorted by distance to the firstElement:
        Set<IdentityKey<CtElement>> ctParents = new LinkedHashSet<>();
        ctParents.add(IdentityKey.of(firstElement));
        parents(firstElement).forEach(element -> ctParents.add(IdentityKey.of(element)));

        for (CtElement other : others) {
            // only keep the parents that the firstElement and the other have in common
            ctParents.retainAll(newHashSet(parents(other).iterator(), IdentityKey::of));
        }

        // the first element in the set is the closest common parent
        return ctParents.iterator().next().value();
    }

    public static SourcePosition findPosition(CtElement ctElement) {
        if (ctElement.getPosition().isValidPosition()) {
            return ctElement.getPosition();
        }

        for (CtElement element : parents(ctElement)) {
            if (element.getPosition().isValidPosition()) {
                return element.getPosition();
            }
        }

        return null;
    }

    public static CtElement findValidPosition(CtElement ctElement) {
        CtElement result = ctElement;
        while (result != null && !result.getPosition().isValidPosition()) {
            result = result.getParent();
        }
        return result;
    }
}
