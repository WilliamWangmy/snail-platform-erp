package com.snail.platform.framework.archunit;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaMethodReference;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * 输出稳定规则编号与依赖证据的包内条件实现。
 */
final class RuleConditions {

    static final String A01 = "A-01 API_LAYER_ISOLATION";
    static final String A02 = "A-02 API_LIGHT_DEPENDENCY";
    static final String A03 = "A-03 SERVICE_DEPENDENCY_DIRECTION";
    static final String A04 = "A-04 CONTROLLER_LAYERING";
    static final String A05 = "A-05 SUBDOMAIN_ISOLATION";
    static final String A06 = "A-06 NO_CROSS_SERVICE_DATA_OR_TX";
    static final String A07 = "A-07 OPTIONAL_INFRA_ISOLATION";
    static final String A08 = "A-08 NO_LOCALE_SET_DEFAULT";
    static final String A09 = "A-09 BUSINESS_I18N_CONTRACT";

    private static final String REST_CONTROLLER = "org.springframework.web.bind.annotation.RestController";
    private static final String CONTROLLER = "org.springframework.web.bind.annotation.Controller";
    private static final String TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional";
    private static final List<String> TRANSACTION_MANAGER_PROPERTIES = List.of("transactionManager", "value");

    private RuleConditions() {
    }

    static ArchCondition<JavaClass> forbiddenDependencies(
            String rule, BiPredicate<JavaClass, JavaClass> forbiddenTarget, String boundary) {
        return new ForbiddenDependencyCondition(rule, forbiddenTarget, boundary);
    }

    static ArchCondition<JavaClass> noLocaleSetDefault() {
        return new NoLocaleSetDefaultCondition();
    }

    static ArchCondition<JavaClass> noCrossServiceDataAccess(ArchitectureScope scope) {
        return new CrossServiceDataAccessCondition(scope);
    }

    static boolean isController(JavaClass javaClass) {
        return hasControllerAnnotation(javaClass, new HashSet<>());
    }

    private static boolean hasControllerAnnotation(JavaClass type, Set<String> visitedTypes) {
        if (type == null || !visitedTypes.add(type.getName())) {
            return false;
        }
        for (JavaAnnotation<?> annotation : type.getAnnotations()) {
            if (isControllerAnnotation(annotation.getRawType(), new HashSet<>())) {
                return true;
            }
        }
        Optional<JavaClass> superclass = type.getRawSuperclass();
        if (superclass.isPresent() && hasControllerAnnotation(superclass.get(), visitedTypes)) {
            return true;
        }
        for (JavaClass implementedInterface : type.getRawInterfaces()) {
            if (hasControllerAnnotation(implementedInterface, visitedTypes)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isControllerAnnotation(JavaClass annotation, Set<String> visited) {
        String name = annotation.getName();
        if (name.equals(REST_CONTROLLER) || name.equals(CONTROLLER)) {
            return true;
        }
        if (!visited.add(name)) {
            return false;
        }
        for (JavaAnnotation<?> meta : annotation.getAnnotations()) {
            if (isControllerAnnotation(meta.getRawType(), visited)) {
                return true;
            }
        }
        return false;
    }

    private static final class ForbiddenDependencyCondition extends ArchCondition<JavaClass> {

        private final String rule;
        private final BiPredicate<JavaClass, JavaClass> forbiddenTarget;
        private final String boundary;

        private ForbiddenDependencyCondition(String rule, BiPredicate<JavaClass, JavaClass> forbiddenTarget,
                                             String boundary) {
            super("not depend on targets forbidden by " + rule);
            this.rule = rule;
            this.forbiddenTarget = forbiddenTarget;
            this.boundary = boundary;
        }

        @Override
        public void check(JavaClass origin, ConditionEvents events) {
            for (com.tngtech.archunit.core.domain.Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                if (forbiddenTarget.test(origin, dependency.getTargetClass())) {
                    events.add(SimpleConditionEvent.violated(dependency,
                            "[" + rule + "] " + boundary + "：" + dependency.getDescription()));
                }
            }
        }
    }

    private static final class NoLocaleSetDefaultCondition extends ArchCondition<JavaClass> {

        private NoLocaleSetDefaultCondition() {
            super("not call Locale.setDefault directly");
        }

        @Override
        public void check(JavaClass origin, ConditionEvents events) {
            for (JavaMethodCall call : origin.getMethodCallsFromSelf()) {
                if (isLocaleSetDefault(call.getTargetOwner(), call.getName())) {
                    events.add(SimpleConditionEvent.violated(call,
                            "[" + A08 + "] 禁止直接改写 JVM 默认 Locale，应使用 framework-i18n 上下文："
                                    + call.getDescription()));
                }
            }
            for (JavaMethodReference reference : origin.getMethodReferencesFromSelf()) {
                if (isLocaleSetDefault(reference.getTargetOwner(), reference.getName())) {
                    events.add(SimpleConditionEvent.violated(reference,
                            "[" + A08 + "] 禁止直接改写 JVM 默认 Locale，应使用 framework-i18n 上下文："
                                    + reference.getDescription()));
                }
            }
        }

        private static boolean isLocaleSetDefault(JavaClass targetOwner, String methodName) {
            return targetOwner.getName().equals("java.util.Locale") && methodName.equals("setDefault");
        }
    }

    private static final class TransactionalBinding {

        private final JavaAnnotation<?> usage;
        private final JavaAnnotation<?> transactional;

        private TransactionalBinding(JavaAnnotation<?> usage, JavaAnnotation<?> transactional) {
            this.usage = usage;
            this.transactional = transactional;
        }
    }

    private static final class CrossServiceDataAccessCondition extends ArchCondition<JavaClass> {

        private final ArchitectureScope scope;

        private CrossServiceDataAccessCondition(ArchitectureScope scope) {
            super("not use foreign module data access or bind a foreign transaction manager");
            this.scope = scope;
        }

        @Override
        public void check(JavaClass origin, ConditionEvents events) {
            String originService = scope.serviceRootPackages().stream()
                    .filter(root -> PackageNames.isSameOrSubpackage(origin.getPackageName(), root))
                    .findFirst().orElse(null);
            if (originService == null) {
                return;
            }
            for (com.tngtech.archunit.core.domain.Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                if (ForbiddenDependencies.isForeignServiceDataAccess(scope, originService, target)) {
                    events.add(SimpleConditionEvent.violated(dependency,
                            "[" + A06 + "] 服务不得直接使用其他服务的数据访问入口或事务管理器："
                                    + dependency.getDescription()));
                }
            }
            Set<String> reportedBindings = new HashSet<>();
            checkClassTransactional(origin, events, reportedBindings);

            Map<String, JavaMethod> effectiveClassMethods = new LinkedHashMap<>();
            JavaClass current = origin;
            Set<String> visitedTypes = new HashSet<>();
            while (current != null && visitedTypes.add(current.getName())) {
                for (JavaMethod method : current.getMethods()) {
                    effectiveClassMethods.putIfAbsent(signature(method), method);
                }
                current = current.getRawSuperclass().orElse(null);
            }
            for (JavaMethod method : effectiveClassMethods.values()) {
                List<TransactionalBinding> bindings = transactionalBindings(method.getAnnotations());
                if (!bindings.isEmpty()) {
                    checkBindings(origin, methodLabel(origin, method), bindings, events, reportedBindings);
                } else {
                    checkInterfaceTransactional(origin, signature(method), events, reportedBindings);
                }
            }
            for (JavaClass implementedInterface : origin.getAllRawInterfaces()) {
                for (JavaMethod method : implementedInterface.getMethods()) {
                    if (!effectiveClassMethods.containsKey(signature(method))) {
                        List<TransactionalBinding> bindings = transactionalBindings(method.getAnnotations());
                        if (!bindings.isEmpty()) {
                            checkBindings(origin, interfaceMethodLabel(origin, method), bindings, events,
                                    reportedBindings);
                        }
                    }
                }
            }
        }

        private void checkClassTransactional(JavaClass origin, ConditionEvents events, Set<String> reportedBindings) {
            JavaClass current = origin;
            Set<String> visitedTypes = new HashSet<>();
            while (current != null && visitedTypes.add(current.getName())) {
                List<TransactionalBinding> bindings = transactionalBindings(current.getAnnotations());
                if (!bindings.isEmpty()) {
                    String label = current.equals(origin)
                            ? origin.getName()
                            : origin.getName() + "（类级注解继承自 " + current.getName() + "）";
                    checkBindings(origin, label, bindings, events, reportedBindings);
                    return;
                }
                current = current.getRawSuperclass().orElse(null);
            }
        }

        private void checkInterfaceTransactional(JavaClass origin, String methodSignature, ConditionEvents events,
                                                 Set<String> reportedBindings) {
            for (JavaClass implementedInterface : origin.getAllRawInterfaces()) {
                for (JavaMethod method : implementedInterface.getMethods()) {
                    if (!signature(method).equals(methodSignature)) {
                        continue;
                    }
                    List<TransactionalBinding> bindings = transactionalBindings(method.getAnnotations());
                    if (!bindings.isEmpty()) {
                        checkBindings(origin, interfaceMethodLabel(origin, method), bindings, events, reportedBindings);
                    }
                }
            }
        }

        private void checkBindings(JavaClass origin, String annotatedElement, List<TransactionalBinding> bindings,
                                   ConditionEvents events, Set<String> reportedBindings) {
            for (TransactionalBinding binding : bindings) {
                JavaAnnotation<?> annotation = binding.transactional;
                for (String property : TRANSACTION_MANAGER_PROPERTIES) {
                    if (!annotation.hasExplicitlyDeclaredProperty(property)) {
                        continue;
                    }
                    Object value = annotation.getExplicitlyDeclaredProperty(property);
                    if (!(value instanceof String manager) || manager.isBlank()
                            || manager.equals("transactionManager")) {
                        continue;
                    }
                    if (!bindsForeignTransactionManager(origin, manager)) {
                        continue;
                    }
                    if (reportedBindings.add(annotatedElement + "|" + manager)) {
                        events.add(SimpleConditionEvent.violated(binding.usage,
                                "[" + A06 + "] " + annotatedElement + " 的 @Transactional 显式绑定其他服务事务管理器 '"
                                        + manager + "'"));
                    }
                }
            }
        }

        private static List<TransactionalBinding> transactionalBindings(
                Set<? extends JavaAnnotation<?>> annotations) {
            List<TransactionalBinding> bindings = new ArrayList<>();
            for (JavaAnnotation<?> annotation : annotations) {
                collectTransactional(annotation, annotation, new HashSet<>(), bindings);
            }
            return bindings;
        }

        private static void collectTransactional(JavaAnnotation<?> usage, JavaAnnotation<?> current,
                                                 Set<String> visited, List<TransactionalBinding> bindings) {
            JavaClass type = current.getRawType();
            if (type.getName().equals(TRANSACTIONAL)) {
                bindings.add(new TransactionalBinding(usage, current));
                return;
            }
            if (!visited.add(type.getName())) {
                return;
            }
            for (JavaAnnotation<?> metaAnnotation : type.getAnnotations()) {
                collectTransactional(usage, metaAnnotation, visited, bindings);
            }
        }

        private static String methodLabel(JavaClass origin, JavaMethod method) {
            if (method.getOwner().equals(origin)) {
                return method.getDescription();
            }
            return origin.getName() + " 继承自 " + method.getOwner().getName() + " 的方法 " + method.getDescription();
        }

        private static String interfaceMethodLabel(JavaClass origin, JavaMethod method) {
            return origin.getName() + " 实现接口方法 " + method.getDescription();
        }

        private static String signature(JavaMethod method) {
            StringBuilder signature = new StringBuilder(method.getName()).append('(');
            boolean first = true;
            for (JavaClass parameterType : method.getRawParameterTypes()) {
                if (!first) {
                    signature.append(',');
                }
                signature.append(parameterType.getName());
                first = false;
            }
            return signature.append(')').toString();
        }

        private boolean bindsForeignTransactionManager(JavaClass origin, String manager) {
            String ownService = scope.serviceRootPackages().stream()
                    .filter(root -> PackageNames.isSameOrSubpackage(origin.getPackageName(), root))
                    .findFirst().orElse(null);
            if (ownService == null || mentionsService(manager, simpleName(ownService))) {
                return false;
            }
            for (String serviceRoot : scope.serviceRootPackages()) {
                if (!serviceRoot.equals(ownService) && mentionsService(manager, simpleName(serviceRoot))) {
                    return true;
                }
            }
            return false;
        }

        private static String simpleName(String serviceRoot) {
            int separator = serviceRoot.lastIndexOf('.');
            return separator < 0 ? serviceRoot : serviceRoot.substring(separator + 1);
        }

        private static boolean mentionsService(String manager, String serviceAlias) {
            String lowerManager = manager.toLowerCase(Locale.ROOT);
            String lowerAlias = serviceAlias.toLowerCase(Locale.ROOT);
            int fromIndex = 0;
            while (fromIndex <= lowerManager.length() - lowerAlias.length()) {
                int index = lowerManager.indexOf(lowerAlias, fromIndex);
                if (index < 0) {
                    return false;
                }
                int end = index + lowerAlias.length();
                boolean startBoundary = index == 0 || !Character.isLetterOrDigit(lowerManager.charAt(index - 1));
                boolean endBoundary = end == lowerManager.length()
                        || !Character.isLetterOrDigit(lowerManager.charAt(end))
                        || Character.isUpperCase(manager.charAt(end));
                if (startBoundary && endBoundary) {
                    return true;
                }
                fromIndex = index + 1;
            }
            return false;
        }
    }
}
