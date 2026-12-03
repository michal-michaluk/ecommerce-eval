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

/**
 * The shared-model/slice boundary of the shopping context, executable.
 *
 * <p>The context is one root package split in two directions: {@code money}, {@code offer}, {@code delivery}, {@code customer},
 * {@code payment}, {@code handover}, {@code order} and {@code error} are the jointly owned, immutable and public model every slice
 * reads — an amount and its four-amount totals, an offer's availability and its snapshot, a delivery range and its catalogue, the
 * one address with the contact, invoicing and recipient built on it, the payment request and confirmation, the handover payload
 * with its two handover contracts, the order the checkout freezes with its lines, delivery, payment, invoicing and intake, the
 * archive port and the service's one exception — and {@code basket}, {@code checkout} and {@code browsing} are the three vertical
 * slices (D5, D6). The six shared rule factories are instantiated once per package.
 *
 * <p>A slice's {@code sharedModelUsed} is the shared model packages, the only foreign packages it may depend on. Its
 * {@code sharedModelExposed} is the same list, which subtracts nothing: every type the slice itself owns stays unexposed, so
 * {@code modelIsolation} forbids any class outside the slice from touching it. That one predicate is what forbids a shared model
 * type reaching back into the slice, which {@code sharedModelDependsOnNoSlice} states directly — and the three slices are closed
 * against each other the same way, in every direction (DoD25, {@code archunit.shared-model-isolation-access}).
 *
 * <p>The shared model packages expose all of themselves by design, so a {@code modelIsolation} of their own would filter every
 * one of their classes out and check nothing; the direction that bites is the one {@code sharedModelDependsOnNoSlice} states, and
 * it names all eight packages, so a shared type that grows a dependency on a slice turns it red instead of leaving the list.
 */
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

    /** The shared model packages as {@code ..}-suffixed patterns — the whole list a slice may read and no shared type may leave. */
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

    /**
     * The browsing slice's six rules, selected but not yet filled: the package holds no class until its read nodes land, so each
     * tolerates an empty selection ({@code allowEmptyShould}). They are not inert — a temporary public browsing model type accessed
     * from {@code shop.shopping} turned {@code browsingModelIsolation} red, and a browsing type naming a public basket class turned
     * {@code browsingDependsOnNoBasketType} red. Both probes were removed, because the references they need are exactly the code the
     * rules forbid.
     */
    @ArchTest
    public static final ArchRule browsingAdaptersDependencies =
            ArchitectureDescription.adaptersDependencies(BROWSING, sharedModelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingServicesDependencies =
            ArchitectureDescription.servicesDependencies(BROWSING, sharedModelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingModelDependencies =
            ArchitectureDescription.modelDependencies(BROWSING, sharedModelUsed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingAdaptersIsolation =
            ArchitectureDescription.adaptersIsolation(BROWSING).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingServicesIsolation =
            ArchitectureDescription.servicesIsolation(BROWSING, ArchitectureDescription.mediators).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingModelIsolation =
            ArchitectureDescription.modelIsolation(BROWSING, sharedModelExposed).allowEmptyShould(true);

    @ArchTest
    public static final ArchRule sharedModelDependsOnNoSlice =
            noClasses().that().resideInAnyPackage(SHARED_MODEL)
                    .should().dependOnClassesThat().resideInAnyPackage(BASKET + "..", CHECKOUT + "..", BROWSING + "..");

    /**
     * DoD25: the three slices of this context meet through the shared model and nowhere else, so none may name another's type. The
     * compiler already refuses most of it — every slice is package-private — and these rules are the assertion that the contract
     * they meet through is the shared model one, which is what a widened visibility would break first.
     *
     * <p>The two directions out of browsing tolerate an empty selection ({@code allowEmptyShould}) because the slice holds no type
     * yet: its read nodes land one element at a time. The four directions out of the basket and the checkout do not, because both
     * slices hold types today — "neither reaches into browsing" is asserted non-vacuously from the day the package exists. A
     * temporary browsing type that named a public basket class turned the browsing half red and left this half green, which is the
     * pair behaving as its subjects' emptiness predicts.
     *
     * <p>The basket-versus-checkout pair is not vacuous either: it was exercised once with a {@code public} checkout record named
     * from a basket type, and it failed as it should. That experiment cannot be kept as a test — the reference it needs is exactly
     * the code the rule forbids — so this note is the record of it, the way {@code refusesAPortThatReservesStock} records the other
     * one.
     */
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
                    .should().dependOnClassesThat().resideInAnyPackage(BASKET + "..")
                    .allowEmptyShould(true);

    @ArchTest
    public static final ArchRule browsingDependsOnNoCheckoutType =
            noClasses().that().resideInAPackage(BROWSING + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(CHECKOUT + "..")
                    .allowEmptyShould(true);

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

    /**
     * The gate above must not be vacuous: a port shaped the way fulfilment's is — one operation that holds stock — is refused
     * by it, so a future {@code reserve…} on the basket's path turns the rule red instead of quietly passing (DoD17).
     */
    @Test
    void refusesAPortThatReservesStock() {
        JavaClasses theForbiddenShape = new ClassFileImporter().importClasses(StockHoldingPort.class);

        assertThatThrownBy(() -> ArchitectureDescription.noReservationOperations(CONTEXT).check(theForbiddenShape))
                .hasMessageContaining("reserveProductQuantity");
    }

    /** Fulfilment's own port, which the basket may never reach for (R6, element 08 §Port). */
    interface StockHoldingPort {

        int reserveProductQuantity(String productId, int quantity);
    }

    /**
     * The gate above must not be vacuous either: each of the eight patterns names at least one production class, so
     * {@code sharedModelDependsOnNoSlice} checks a filled list rather than an empty one a renamed package would leave behind.
     */
    @Test
    void everySharedModelPackageHoldsAType() {
        JavaClasses theContext = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("shop.shopping");

        assertThat(theContext.stream().map(JavaClass::getPackageName).toList())
                .contains(MONEY, OFFER, DELIVERY, CUSTOMER, PAYMENT, HANDOVER, ORDER, ERROR);
    }
}
