package shop.fulfillment;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "shop.fulfillment", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    public static final String KERNEL = "shop.fulfillment.kernel";
    public static final String PROCESSING = "shop.fulfillment.processing";
    public static final String PARCEL = "shop.fulfillment.parcel";
    public static final String ORDERS = "shop.fulfillment.orders";
    public static final String CUSTOMER = "shop.fulfillment.customer";
    public static final String ISSUES = "shop.fulfillment.issues";

    public static final DescribedPredicate<JavaClass> sharedKernelExposed = resideInAPackage(KERNEL + "..");
    public static final DescribedPredicate<JavaClass> sharedKernelUsed = resideInAPackage(KERNEL + "..");

    @ArchTest
    public static final ArchRule processingAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(PROCESSING, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule processingServicesDependencies =
            ArchitectureDescription.servicesDependencies(PROCESSING, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule processingModelDependencies =
            ArchitectureDescription.modelDependencies(PROCESSING, sharedKernelUsed);

    @ArchTest
    public static final ArchRule processingAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(PROCESSING).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule processingServicesIsolation =
            ArchitectureDescription.servicesIsolation(PROCESSING, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule processingModelIsolation =
            ArchitectureDescription.modelIsolation(PROCESSING, sharedKernelExposed);

    @ArchTest
    public static final ArchRule parcelAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(PARCEL, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule parcelServicesDependencies =
            ArchitectureDescription.servicesDependencies(PARCEL, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule parcelModelDependencies =
            ArchitectureDescription.modelDependencies(PARCEL, sharedKernelUsed);

    @ArchTest
    public static final ArchRule parcelAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(PARCEL).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule parcelServicesIsolation =
            ArchitectureDescription.servicesIsolation(PARCEL, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule parcelModelIsolation =
            ArchitectureDescription.modelIsolation(PARCEL, sharedKernelExposed);

    @ArchTest
    public static final ArchRule kernelModelIsolation =
            ArchitectureDescription.modelIsolation(KERNEL, sharedKernelExposed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule ordersAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(ORDERS, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule ordersServicesDependencies =
            ArchitectureDescription.servicesDependencies(ORDERS, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule ordersModelDependencies =
            ArchitectureDescription.modelDependencies(ORDERS, sharedKernelUsed);

    @ArchTest
    public static final ArchRule ordersAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(ORDERS).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule ordersServicesIsolation =
            ArchitectureDescription.servicesIsolation(ORDERS, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule ordersModelIsolation =
            ArchitectureDescription.modelIsolation(ORDERS, sharedKernelExposed);

    @ArchTest
    public static final ArchRule ordersDependsOnNoWriteSlice =
            noClasses().that().resideInAPackage(ORDERS + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(PROCESSING + "..", PARCEL + "..");

    @ArchTest
    public static final ArchRule customerAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(CUSTOMER, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule customerServicesDependencies =
            ArchitectureDescription.servicesDependencies(CUSTOMER, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule customerModelDependencies =
            ArchitectureDescription.modelDependencies(CUSTOMER, sharedKernelUsed);

    @ArchTest
    public static final ArchRule customerAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(CUSTOMER).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule customerServicesIsolation =
            ArchitectureDescription.servicesIsolation(CUSTOMER, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule customerModelIsolation =
            ArchitectureDescription.modelIsolation(CUSTOMER, sharedKernelExposed);

    @ArchTest
    public static final ArchRule customerDependsOnNoWriteSlice =
            noClasses().that().resideInAPackage(CUSTOMER + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(PROCESSING + "..", PARCEL + "..");

    @ArchTest
    public static final ArchRule issuesAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(ISSUES, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule issuesServicesDependencies =
            ArchitectureDescription.servicesDependencies(ISSUES, sharedKernelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule issuesModelDependencies =
            ArchitectureDescription.modelDependencies(ISSUES, sharedKernelUsed);

    @ArchTest
    public static final ArchRule issuesAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(ISSUES).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule issuesServicesIsolation =
            ArchitectureDescription.servicesIsolation(ISSUES, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule issuesModelIsolation =
            ArchitectureDescription.modelIsolation(ISSUES, sharedKernelExposed);

    @ArchTest
    public static final ArchRule issuesDependsOnNoWriteSlice =
            noClasses().that().resideInAPackage(ISSUES + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(PROCESSING + "..", PARCEL + "..");

    @ArchTest
    public static final ArchRule writeSlicesDependOnNoReadSlice =
            noClasses().that().resideInAnyPackage(PROCESSING + "..", PARCEL + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(ORDERS + "..", CUSTOMER + "..", ISSUES + "..");

    @ArchTest
    public static final ArchRule processingDependsOnNoSlice =
            noClasses().that().resideInAPackage(PROCESSING + "..")
                    .should().dependOnClassesThat().resideInAPackage(PARCEL + "..");

    @ArchTest
    public static final ArchRule parcelDependsOnNoSlice =
            noClasses().that().resideInAPackage(PARCEL + "..")
                    .should().dependOnClassesThat().resideInAPackage(PROCESSING + "..");

    @ArchTest
    public static final ArchRule kernelDependsOnNoSlice =
            noClasses().that().resideInAPackage(KERNEL + "..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(PROCESSING + "..", PARCEL + "..", ORDERS + "..", CUSTOMER + "..", ISSUES + "..");
}
