package shop.catalog;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;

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
