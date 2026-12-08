/*
 * Handlebars.java: https://github.com/jknack/handlebars.java
 * Apache License Version 2.0 http://www.apache.org/licenses/LICENSE-2.0
 * Copyright (c) 2012 Edgar Espina
 */
package dev.handlebarsjava.internal.compiler;

import com.palantir.javapoet.*;
import dev.handlebarsjava.compiler.UnresolvedTypeException;
import java.util.*;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/** Reads javac's current symbols without loading application classes. */
public final class ProcessingTypes {
    private static final String HELPER = "dev.handlebarsjava.Helper";
    private static final Map<String, String> SHORTHANDS = Map.of(
            "mapOf",
            "java.util.Map",
            "listOf",
            "java.util.List",
            "setOf",
            "java.util.Set",
            "optionalOf",
            "java.util.Optional");
    private final Elements elements;
    private final Types types;

    public ProcessingTypes(ProcessingEnvironment environment) {
        elements = environment.getElementUtils();
        types = environment.getTypeUtils();
    }

    public CompilerType resolve(String signature) {
        var parser = new Signature(signature);
        var type = parser.parse();
        parser.spaces();
        if (parser.index != signature.length()) throw parser.invalid();
        if (!(type instanceof DeclaredType) && !(type instanceof ArrayType)) {
            throw new IllegalArgumentException("Model must be a class or interface type: " + signature);
        }
        return of(type);
    }

    public List<CompilerHelper> helpers(Collection<String> names) {
        var all = new LinkedHashSet<String>();
        all.add("dev.handlebarsjava.BuiltinHelper");
        all.addAll(names);
        var result = new ArrayList<CompilerHelper>();
        for (var name : all) {
            String method = null;
            var className = name;
            if (elements.getTypeElement(name) == null) {
                var separator = name.lastIndexOf('.');
                if (separator > 0 && elements.getTypeElement(name.substring(0, separator)) != null) {
                    className = name.substring(0, separator);
                    method = name.substring(separator + 1);
                }
            }
            var type = resolve(className);
            if (((SourceType) type).mirror instanceof DeclaredType d
                    && !d.getTypeArguments().isEmpty()) {
                throw new IllegalArgumentException("Helper must be a class name, not a parameterized type: " + name);
            }
            var helpers = ((SourceType) type).helpers(method);
            if (helpers.isEmpty())
                throw new IllegalArgumentException("No public helper methods found in '" + name + "'.");
            result.addAll(helpers);
        }
        return List.copyOf(result);
    }

    private TypeElement element(String name) {
        name = SHORTHANDS.getOrDefault(name, name);
        var element = elements.getTypeElement(name);
        if (element == null && name.contains("$")) element = elements.getTypeElement(name.replace('$', '.'));
        if (element == null && name.indexOf('.') < 0) element = elements.getTypeElement("java.lang." + name);
        if (element == null) throw new UnresolvedTypeException(name);
        for (Element enclosing = element;
                enclosing instanceof TypeElement;
                enclosing = enclosing.getEnclosingElement()) {
            if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
                throw new IllegalArgumentException(
                        "Type '" + name + "' must be public (including enclosing types) for generated templates.");
            }
        }
        return element;
    }

    private CompilerType of(TypeMirror mirror) {
        if (mirror.getKind() == TypeKind.ERROR) throw new UnresolvedTypeException(mirror.toString());
        if (mirror instanceof TypeVariable v) return of(v.getUpperBound());
        if (mirror instanceof WildcardType w) return of(w.getExtendsBound() == null ? object() : w.getExtendsBound());
        return new SourceType(mirror);
    }

    private TypeMirror object() {
        return elements.getTypeElement("java.lang.Object").asType();
    }

    private static TypeName unannotated(TypeName name) {
        if (name instanceof ParameterizedTypeName p) {
            var arguments =
                    p.typeArguments().stream().map(ProcessingTypes::unannotated).toList();
            return p.enclosingType() == null
                    ? ParameterizedTypeName.get(p.rawType().withoutAnnotations(), arguments.toArray(TypeName[]::new))
                    : ((ParameterizedTypeName) unannotated(p.enclosingType()))
                            .nestedClass(p.rawType().simpleName(), arguments);
        }
        if (name instanceof ArrayTypeName a) return ArrayTypeName.of(unannotated(a.componentType()));
        if (name instanceof WildcardTypeName w) {
            return w.lowerBounds().isEmpty()
                    ? WildcardTypeName.subtypeOf(unannotated(w.upperBounds().getFirst()))
                    : WildcardTypeName.supertypeOf(unannotated(w.lowerBounds().getFirst()));
        }
        if (name instanceof TypeVariableName v) {
            if (v.bounds().isEmpty()) return ClassName.get(Object.class);
            var bound = v.bounds().getFirst();
            return bound instanceof ParameterizedTypeName p
                    ? p.rawType().withoutAnnotations()
                    : bound.withoutAnnotations();
        }
        return name.withoutAnnotations();
    }

    private final class SourceType implements CompilerType {
        private final TypeMirror mirror;

        private SourceType(TypeMirror mirror) {
            this.mirror = mirror;
        }

        @Override
        public TypeName typeName() {
            return unannotated(TypeName.get(mirror));
        }

        @Override
        public boolean isPrimitive() {
            return mirror.getKind().isPrimitive();
        }

        @Override
        public boolean isArray() {
            return mirror.getKind() == TypeKind.ARRAY;
        }

        @Override
        public CompilerType componentType() {
            return of(((ArrayType) mirror).getComponentType());
        }

        @Override
        public boolean isAssignableTo(String name) {
            var target = elements.getTypeElement(name);
            return target != null && types.isAssignable(types.erasure(mirror), types.erasure(target.asType()));
        }

        @Override
        public boolean isAssignableTo(CompilerType target) {
            return target instanceof ProcessingTypes.SourceType s
                    && types.isAssignable(types.erasure(mirror), types.erasure(s.mirror));
        }

        @Override
        public @Nullable CompilerType optionalValue() {
            if (!(mirror instanceof DeclaredType d)
                    || !((TypeElement) d.asElement()).getQualifiedName().contentEquals("java.util.Optional")) {
                return null;
            }
            return d.getTypeArguments().isEmpty()
                    ? of(object())
                    : of(d.getTypeArguments().get(0));
        }

        @Override
        public CompilerType iterableType() {
            if (isArray()) return componentType();
            var name = isAssignableTo("java.util.Map") ? "java.util.Map" : "java.lang.Iterable";
            var supertype = supertype(mirror, name);
            if (supertype instanceof DeclaredType d && !d.getTypeArguments().isEmpty()) {
                return of(d.getTypeArguments().get(name.equals("java.util.Map") ? 1 : 0));
            }
            return of(object());
        }

        private @Nullable TypeMirror supertype(TypeMirror current, String name) {
            if (current instanceof DeclaredType d
                    && ((TypeElement) d.asElement()).getQualifiedName().contentEquals(name)) return current;
            for (var parent : types.directSupertypes(current)) {
                var found = supertype(parent, name);
                if (found != null) return found;
            }
            return null;
        }

        private List<? extends Element> members() {
            return mirror instanceof DeclaredType d ? elements.getAllMembers((TypeElement) d.asElement()) : List.of();
        }

        private TypeMirror memberType(Element member) {
            return types.asMemberOf((DeclaredType) mirror, member);
        }

        @Override
        public @Nullable Accessor accessor(String property) {
            if (property == null || property.isEmpty() || is("java.lang.Object")) return null;
            var cap = Character.toUpperCase(property.charAt(0)) + property.substring(1);
            for (var name : List.of(property, "get" + cap, "is" + cap)) {
                for (var member : members()) {
                    if (member instanceof ExecutableElement m
                            && m.getKind() == ElementKind.METHOD
                            && m.getSimpleName().contentEquals(name)
                            && m.getParameters().isEmpty()
                            && m.getModifiers().contains(Modifier.PUBLIC)) {
                        var result = ((ExecutableType) memberType(m)).getReturnType();
                        if (result.getKind() != TypeKind.VOID) {
                            return new Accessor(name, true, this, of(result), nullability(m, result, property));
                        }
                    }
                }
            }
            for (var member : members()) {
                if (member.getKind() == ElementKind.FIELD
                        && member.getSimpleName().contentEquals(property)
                        && member.getModifiers().contains(Modifier.PUBLIC)) {
                    var result = memberType(member);
                    return new Accessor(property, false, this, of(result), nullability(member, result, property));
                }
            }
            return null;
        }

        @Override
        public List<CompilerHelper> helpers() {
            return helpers(null);
        }

        private List<CompilerHelper> helpers(String selectedMethod) {
            var result = new ArrayList<CompilerHelper>();
            if (!(mirror instanceof DeclaredType d)) return result;
            var owner = (TypeElement) d.asElement();
            var providerPrefix = annotationValue(owner, HELPER + ".Provider", "prefix");
            var prefix = providerPrefix == null ? "" : providerPrefix;
            if (owner.getKind() == ElementKind.ENUM) {
                if (!isAssignableTo(HELPER)) return result;
                for (var field : owner.getEnclosedElements()) {
                    if (field.getKind() == ElementKind.ENUM_CONSTANT) {
                        var constant = field.getSimpleName().toString();
                        if (selectedMethod != null && !selectedMethod.equals(constant)) continue;
                        var alias = annotationValue(field, HELPER + ".Method", "value");
                        result.add(new CompilerHelper(
                                prefix + (alias == null || alias.isBlank() ? constant.toLowerCase(Locale.ROOT) : alias),
                                this,
                                "apply",
                                of(object()),
                                null,
                                constant,
                                true,
                                true,
                                List.of(new CompilerHelper.Parameter(
                                        CompilerHelper.Role.OPTIONS,
                                        of(element("dev.handlebarsjava.Options").asType()),
                                        0,
                                        "options"))));
                    }
                }
                return result;
            }
            boolean hasAnnotatedMethods = members().stream()
                    .filter(ExecutableElement.class::isInstance)
                    .map(ExecutableElement.class::cast)
                    .anyMatch(m -> m.getKind() == ElementKind.METHOD
                            && m.getModifiers().contains(Modifier.PUBLIC)
                            && !objectMethod(m)
                            && annotated(m, HELPER + ".Method"));
            for (var member : members()) {
                if (!(member instanceof ExecutableElement m)
                        || m.getKind() != ElementKind.METHOD
                        || !m.getModifiers().contains(Modifier.PUBLIC)
                        || (selectedMethod != null
                                ? !m.getSimpleName().contentEquals(selectedMethod)
                                : hasAnnotatedMethods && !annotated(m, HELPER + ".Method"))
                        || objectMethod(m)) continue;
                var alias = annotationValue(m, HELPER + ".Method", "value");
                var name = prefix
                        + (alias == null || alias.isBlank() ? m.getSimpleName().toString() : alias);
                var executable = (ExecutableType) memberType(m);
                var parameters = new ArrayList<CompilerHelper.Parameter>();
                boolean block = false;
                int positional = 0;
                int blocks = 0;
                for (int i = 0; i < m.getParameters().size(); i++) {
                    var parameter = m.getParameters().get(i);
                    var type = of(executable.getParameterTypes().get(i));
                    var parameterName = parameter.getSimpleName().toString();
                    if (type.isAssignableTo("dev.handlebarsjava.Options")) {
                        block = true;
                        parameters.add(new CompilerHelper.Parameter(CompilerHelper.Role.OPTIONS, type, -1, null));
                    } else if (type.isAssignableTo("dev.handlebarsjava.TemplateBlock") && blocks < 2) {
                        block = true;
                        var role = blocks++ == 0 ? CompilerHelper.Role.FN : CompilerHelper.Role.INVERSE;
                        parameters.add(new CompilerHelper.Parameter(role, type, -1, null));
                    } else if (annotated(parameter, HELPER + ".Context")) {
                        parameters.add(new CompilerHelper.Parameter(CompilerHelper.Role.CONTEXT, type, -1, null));
                    } else if (annotated(parameter, HELPER + ".Hash")) {
                        var hash = annotationValue(parameter, HELPER + ".Hash", "value");
                        if (hash == null || hash.isBlank()) hash = parameterName;
                        parameters.add(new CompilerHelper.Parameter(CompilerHelper.Role.ARGUMENT, type, -1, hash));
                    } else {
                        parameters.add(new CompilerHelper.Parameter(
                                CompilerHelper.Role.ARGUMENT, type, positional++, parameterName));
                    }
                }
                var returnType = executable.getReturnType();
                result.add(new CompilerHelper(
                        name,
                        this,
                        m.getSimpleName().toString(),
                        of(returnType),
                        nullability(m, returnType, m.getSimpleName().toString()),
                        null,
                        block,
                        m.getModifiers().contains(Modifier.STATIC),
                        parameters));
            }
            return result;
        }

        private @Nullable Boolean nullability(Element member, TypeMirror result, String property) {
            if (result.getKind().isPrimitive()) return false;
            var value = annotations(member.getAnnotationMirrors());
            if (value == null) value = annotations(result.getAnnotationMirrors());
            if (value != null) return value;
            var owner = (TypeElement) ((DeclaredType) mirror).asElement();
            for (var field : owner.getEnclosedElements()) {
                if ((field.getKind() == ElementKind.FIELD || field.getKind() == ElementKind.RECORD_COMPONENT)
                        && field.getSimpleName().contentEquals(property)) {
                    value = annotations(field.getAnnotationMirrors());
                    if (value == null) value = annotations(field.asType().getAnnotationMirrors());
                    if (value != null) return value;
                }
            }
            value = annotations(owner.getAnnotationMirrors());
            return value == null ? annotations(elements.getPackageOf(owner).getAnnotationMirrors()) : value;
        }
    }

    private boolean objectMethod(ExecutableElement method) {
        var name = method.getSimpleName().toString();
        var count = method.getParameters().size();
        return ((TypeElement) method.getEnclosingElement()).getQualifiedName().contentEquals("java.lang.Object")
                || (count == 0
                        && Set.of("toString", "hashCode", "clone", "finalize", "getClass", "notify", "notifyAll")
                                .contains(name))
                || (name.equals("equals")
                        && count == 1
                        && method.getParameters().getFirst().asType().toString().equals("java.lang.Object"))
                || name.equals("wait");
    }

    private static @Nullable Boolean annotations(List<? extends AnnotationMirror> annotations) {
        for (var annotation : annotations) {
            var value = annotationName(
                    annotation.getAnnotationType().asElement().getSimpleName().toString());
            if (value != null) return value;
        }
        return null;
    }

    private static @Nullable Boolean annotationName(String name) {
        name = name.toLowerCase(Locale.ROOT);
        if (name.contains("nullable")) return true;
        if (name.contains("nonnull") || name.contains("notnull") || name.contains("nullmarked")) return false;
        return null;
    }

    private boolean annotated(Element element, String name) {
        return element.getAnnotationMirrors().stream()
                .anyMatch(a -> a.getAnnotationType().toString().equals(name));
    }

    private @Nullable String annotationValue(Element element, String name) {
        return annotationValue(element, name, "value");
    }

    private @Nullable String annotationValue(Element element, String name, String memberName) {
        for (var annotation : element.getAnnotationMirrors()) {
            if (annotation.getAnnotationType().toString().equals(name)) {
                for (var entry :
                        elements.getElementValuesWithDefaults(annotation).entrySet()) {
                    if (entry.getKey().getSimpleName().contentEquals(memberName))
                        return String.valueOf(entry.getValue().getValue());
                }
            }
        }
        return null;
    }

    private final class Signature {
        private final String signature;
        private int index;

        private Signature(String signature) {
            this.signature = Objects.requireNonNull(signature, "Type signature");
        }

        private void spaces() {
            while (index < signature.length() && Character.isWhitespace(signature.charAt(index))) index++;
        }

        private boolean take(char c) {
            spaces();
            if (index < signature.length() && signature.charAt(index) == c) {
                index++;
                return true;
            }
            return false;
        }

        private IllegalArgumentException invalid() {
            return new IllegalArgumentException(
                    "Invalid model type signature '" + signature + "' at column " + (index + 1));
        }

        private TypeMirror parse() {
            spaces();
            if (take('?')) {
                spaces();
                if (signature.startsWith("extends", index)) {
                    index += 7;
                    return types.getWildcardType(parse(), null);
                }
                if (signature.startsWith("super", index)) {
                    index += 5;
                    return types.getWildcardType(null, parse());
                }
                return types.getWildcardType(null, null);
            }
            int start = index;
            while (index < signature.length()
                    && (Character.isJavaIdentifierPart(signature.charAt(index)) || signature.charAt(index) == '.'))
                index++;
            if (start == index) throw invalid();
            var name = signature.substring(start, index);
            var primitive = switch (name) {
                case "boolean" -> TypeKind.BOOLEAN;
                case "byte" -> TypeKind.BYTE;
                case "short" -> TypeKind.SHORT;
                case "int" -> TypeKind.INT;
                case "long" -> TypeKind.LONG;
                case "char" -> TypeKind.CHAR;
                case "float" -> TypeKind.FLOAT;
                case "double" -> TypeKind.DOUBLE;
                default -> null;
            };
            if (primitive != null) {
                TypeMirror result = types.getPrimitiveType(primitive);
                while (take('[')) {
                    if (!take(']')) throw invalid();
                    result = types.getArrayType(result);
                }
                return result;
            }
            if (!javax.lang.model.SourceVersion.isName(name)) throw invalid();
            var owner = element(name);
            var arguments = new ArrayList<TypeMirror>();
            if (take('<')) {
                do {
                    arguments.add(parse());
                } while (take(','));
                if (!take('>')) throw invalid();
                if (arguments.size() != owner.getTypeParameters().size()) {
                    throw new IllegalArgumentException("Type '" + name + "' requires "
                            + owner.getTypeParameters().size() + " type arguments, got " + arguments.size());
                }
            }
            TypeMirror result;
            try {
                if (owner.getNestingKind().isNested() && !owner.getModifiers().contains(Modifier.STATIC)) {
                    result = types.getDeclaredType(
                            (DeclaredType)
                                    types.erasure(owner.getEnclosingElement().asType()),
                            owner,
                            arguments.toArray(TypeMirror[]::new));
                } else {
                    result = types.getDeclaredType(owner, arguments.toArray(TypeMirror[]::new));
                }
                for (int i = 0; i < arguments.size(); i++) {
                    var argument = arguments.get(i);
                    if (argument.getKind() == TypeKind.WILDCARD) continue;
                    for (var bound : owner.getTypeParameters().get(i).getBounds()) {
                        if (!types.isAssignable(types.erasure(argument), types.erasure(bound))) {
                            throw new IllegalArgumentException("Type argument '" + argument
                                    + "' does not satisfy bound '" + bound + "' of '" + name + "'.");
                        }
                    }
                }
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid model type '" + signature + "': " + e.getMessage(), e);
            }
            while (take('[')) {
                if (!take(']')) throw invalid();
                result = types.getArrayType(result);
            }
            return result;
        }
    }
}
