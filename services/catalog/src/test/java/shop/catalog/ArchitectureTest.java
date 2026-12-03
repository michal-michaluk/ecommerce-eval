package shop.catalog;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;

/**
 * The dependency rules of the catalog context, executable — the six shared rule factories instantiated once for the context.
 *
 * <p>The context is one root package with no slice yet: {@code shop.catalog} holds the application wiring and {@code tools}
 * is the shared kernel the factories already allow. The rules are declared now so the first slice that lands is gated from
 * its own commit instead of from the commit that remembers to write the test; a layer that selects no class of the current
 * scaffold says so with {@code allowEmptyShould} rather than by deleting its rule.
 *
 * <p>Both allow-lists are empty: catalog imports no foreign type, so {@code sharedKernelUsed} names nothing, and it exports
 * none, so {@code sharedKernelExposed} names nothing either — the model rules select the wiring and pass.
 */
@AnalyzeClasses(packages = "shop.catalog", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    public static final String PACKAGE = "shop.catalog";

    public static final DescribedPredicate<JavaClass> sharedKernelExposed = belongToAnyOf();
    public static final DescribedPredicate<JavaClass> sharedKernelUsed = belongToAnyOf();

    @ArchTest
    public static final ArchRule adaptersDependencies =
            ArchitectureDescription.adaptersDependencies(PACKAGE, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule servicesDependencies =
            ArchitectureDescription.servicesDependencies(PACKAGE, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule modelDependencies =
            ArchitectureDescription.modelDependencies(PACKAGE, sharedKernelUsed);

    @ArchTest
    public static final ArchRule adaptersIsolation =
            ArchitectureDescription.adaptersIsolation(PACKAGE).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule servicesIsolation =
            ArchitectureDescription.servicesIsolation(PACKAGE, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule modelIsolation =
            ArchitectureDescription.modelIsolation(PACKAGE, sharedKernelExposed);
}
