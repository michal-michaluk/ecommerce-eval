package shop.shopping;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@AnalyzeClasses(packages = "shop.shopping", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    public static final String MONEY = "shop.shopping.money";
    public static final String OFFER = "shop.shopping.offer";
    public static final String DELIVERY = "shop.shopping.delivery";
    public static final String CUSTOMER = "shop.shopping.customer";
    public static final String PAYMENT = "shop.shopping.payment";
    public static final String HANDOVER = "shop.shopping.handover";
    public static final String ORDER = "shop.shopping.order";
    public static final String ERROR = "shop.shopping.error";
    public static final String BASKET = "shop.shopping.basket";
    public static final String CHECKOUT = "shop.shopping.checkout";
    public static final String BROWSING = "shop.shopping.browsing";
    public static final String CONTEXT = "shop.shopping..";

    public static final String[] SHARED_MODEL = {
            MONEY + "..", OFFER + "..", DELIVERY + "..", CUSTOMER + "..", PAYMENT + "..", HANDOVER + "..", ORDER + "..",
            ERROR + ".."
    };

    public static final DescribedPredicate<JavaClass> sharedModelExposed = resideInAnyPackage(SHARED_MODEL);
    public static final DescribedPredicate<JavaClass> sharedModelUsed = resideInAnyPackage(SHARED_MODEL);

    @ArchTest
    public static final ArchRule basketAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(BASKET, sharedModelUsed);

    @ArchTest
    public static final ArchRule basketServicesDependencies =
            ArchitectureDescription.servicesDependencies(BASKET, sharedModelUsed);

    @ArchTest
    public static final ArchRule basketModelDependencies =
            ArchitectureDescription.modelDependencies(BASKET, sharedModelUsed);

    @ArchTest
    public static final ArchRule basketAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(BASKET);

    @ArchTest
    public static final ArchRule basketServicesIsolation =
            ArchitectureDescription.servicesIsolation(BASKET, ArchitectureDescription.mediators);

    @ArchTest
    public static final ArchRule basketModelIsolation =
            ArchitectureDescription.modelIsolation(BASKET, sharedModelExposed);

    @ArchTest
    public static final ArchRule checkoutAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(CHECKOUT, sharedModelUsed);

    @ArchTest
    public static final ArchRule checkoutServicesDependencies =
            ArchitectureDescription.servicesDependencies(CHECKOUT, sharedModelUsed);

    @ArchTest
    public static final ArchRule checkoutModelDependencies =
            ArchitectureDescription.modelDependencies(CHECKOUT, sharedModelUsed);

    @ArchTest
    public static final ArchRule checkoutAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(CHECKOUT);

    @ArchTest
    public static final ArchRule checkoutServicesIsolation =
            ArchitectureDescription.servicesIsolation(CHECKOUT, ArchitectureDescription.mediators);

    @ArchTest
    public static final ArchRule checkoutModelIsolation =
            ArchitectureDescription.modelIsolation(CHECKOUT, sharedModelExposed);

    @ArchTest
    public static final ArchRule browsingAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(BROWSING, sharedModelUsed);

    @ArchTest
    public static final ArchRule browsingServicesDependencies =
            ArchitectureDescription.servicesDependencies(BROWSING, sharedModelUsed);

    @ArchTest
    public static final ArchRule browsingModelDependencies =
            ArchitectureDescription.modelDependencies(BROWSING, sharedModelUsed);

    @ArchTest
    public static final ArchRule browsingAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(BROWSING);

    @ArchTest
    public static final ArchRule browsingServicesIsolation =
            ArchitectureDescription.servicesIsolation(BROWSING, ArchitectureDescription.mediators);

    @ArchTest
    public static final ArchRule browsingModelIsolation =
            ArchitectureDescription.modelIsolation(BROWSING, sharedModelExposed);

    @ArchTest
    public static final ArchRule sharedModelDependsOnNoSlice =
            noClasses().that().resideInAnyPackage(SHARED_MODEL)
                    .should().dependOnClassesThat().resideInAnyPackage(BASKET + "..", CHECKOUT + "..", BROWSING + "..");

    @ArchTest
    public static final ArchRule basketDependsOnNoCheckoutType =
            noClasses().that().resideInAPackage(BASKET + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(CHECKOUT + "..");

    @ArchTest
    public static final ArchRule checkoutDependsOnNoBasketType =
            noClasses().that().resideInAPackage(CHECKOUT + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(BASKET + "..");

    @ArchTest
    public static final ArchRule browsingDependsOnNoBasketType =
            noClasses().that().resideInAPackage(BROWSING + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(BASKET + "..");

    @ArchTest
    public static final ArchRule browsingDependsOnNoCheckoutType =
            noClasses().that().resideInAPackage(BROWSING + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(CHECKOUT + "..");

    @ArchTest
    public static final ArchRule basketDependsOnNoBrowsingType =
            noClasses().that().resideInAPackage(BASKET + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(BROWSING + "..");

    @ArchTest
    public static final ArchRule checkoutDependsOnNoBrowsingType =
            noClasses().that().resideInAPackage(CHECKOUT + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(BROWSING + "..");

    @ArchTest
    public static final ArchRule noReservationOperationIsDeclared =
            ArchitectureDescription.noReservationOperations(CONTEXT);

    @Test
    void refusesAPortThatReservesStock() {
        JavaClasses theForbiddenShape = new ClassFileImporter().importClasses(StockHoldingPort.class);

        assertThatThrownBy(() -> ArchitectureDescription.noReservationOperations(CONTEXT).check(theForbiddenShape))
                .hasMessageContaining("reserveProductQuantity");
    }

    interface StockHoldingPort {

        int reserveProductQuantity(String productId, int quantity);
    }

    @Test
    void everySharedModelPackageHoldsAType() {
        JavaClasses theContext = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("shop.shopping");

        assertThat(theContext.stream().map(JavaClass::getPackageName).toList())
                .contains(MONEY, OFFER, DELIVERY, CUSTOMER, PAYMENT, HANDOVER, ORDER, ERROR);
    }
}
