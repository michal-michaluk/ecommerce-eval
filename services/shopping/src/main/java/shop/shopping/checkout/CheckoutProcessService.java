package shop.shopping.checkout;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.shopping.customer.Contact;
import shop.shopping.customer.Recipient;
import shop.shopping.customer.RecipientPrefill;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdict;
import shop.shopping.delivery.MethodVerdicts;
import shop.shopping.order.ArchivedBasket;
import shop.shopping.order.BasketArchive;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.money.Totals;
import shop.shopping.order.Intake;
import shop.shopping.order.Order;
import shop.shopping.order.OrderLocation;
import shop.shopping.order.OrderedLine;
import shop.shopping.order.OrderedOrder;
import shop.shopping.offer.OfferContentRead;
import shop.shopping.offer.OfferUnreadable;
import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

/**
 * The four use cases behind element 11's routes: the whole view a page renders, the two whole-block replacements and the one
 * guarded action that creates an order (element 03 §Behaviour).
 *
 * <p><strong>Every route is ownership-checked, and a stranger is told nothing.</strong> The checkout's {@code customerId} is the
 * handover's, taken from the basket aggregate (D68); a mismatch answers {@code 404 CHECKOUT_NOT_FOUND} carrying the
 * {@code basketId} and never a {@code 403}, which would confirm that the basket exists (element 11 §Ownership).
 *
 * <p><strong>The read re-prices nothing it can store.</strong> Element 14 is asked once per selected offer and element 08 replaces
 * the handover's prices, so the four totals are the checkout's own and the difference is reported beside them (D31, D16). Element 10's
 * verdict is recomputed on every read while {@code open} and is never stored (D27, DoD28); once an order exists the read answers
 * {@code ready: true} with both lists empty because the guard already let that content freeze, and re-consulting it could only
 * invent a refusal about an order that exists (element 11 §1, D27). {@code deliveryOptions[]} and the read-only delivery render
 * from element 04's catalogue and the frozen choice — nothing re-decides a method after the freeze.
 *
 * <p><strong>The confirm runs element 11 §4 in its own order, and the freeze point is step 5.</strong> Ownership and state, then
 * {@code revision}, then the re-price against the <em>quoted</em> total, then the guard, then the payment confirmation — and only
 * then the composition, the {@code 201}/{@code 200} answer and the archive. A refusal before step 5 leaves the checkout
 * {@code open} with everything the customer entered (element 03 RULE-9, RULE-13), which is why only steps 1–5 raise. A refusal
 * <em>after</em> it is split by what fulfilment's answer proves (D38): a definite {@code 4xx} clears the four frozen fields and
 * returns the checkout to {@code open}, while an unknown outcome leaves it {@code confirmed} with its order frozen — both are
 * committed answers, so both leave through {@link ConfirmationOutcome} and never as an exception (element 11 §4 step 6).
 *
 * <p><strong>The quoted total is the page's number, not the read's arithmetic.</strong> Step 3 compares against the handover's
 * product value with the frozen choice's own price as the delivery — the two amounts the page showed when it was rendered (D16,
 * {@link DeliveryChoice#price()}) — so a price that moved between the render and the confirm is refused with element 08's three
 * movements ({@code 422 PRICE_CHANGED}), and nobody confirms a number they never saw (element 03 RULE-5, element 08 RP-2).
 *
 * <p><strong>A retry re-decides nothing.</strong> {@code confirmed} replays steps 6–7 with the frozen {@code orderBody}: the same
 * order, the same {@code orderHash} and the same {@code placedAt}, so fulfilment answers {@code 200 duplicate} when the first call
 * landed and {@code 201} when it did not — one order either way (RULE-12, element 12 §Idempotency). {@code ordered} answers from
 * the stored columns without calling fulfilment at all, with {@code duplicate: true} (element 02 VIEW-24).
 *
 * <p><strong>The CRM holds no veto.</strong> The contact write and the {@code ordered} report are best effort, and
 * {@code CRM_UNAVAILABLE} is swallowed here exactly as {@link CustomerData} states: the recipient is the checkout's own and the
 * report is a notification, never a two-phase commit (D11, D14, element 05 RULE-8, element 13 §Port).
 *
 * <p><strong>The read prefills, and only the read.</strong> A checkout holding no recipient answers the one element 05 RULE-1 defines:
 * the customer's last used recipient from {@link LastRecipientStore}, and only when that store is empty what the CRM read still
 * knows — with the read's refusal swallowed, so an outage costs the customer the prefill and nothing else. Nothing is stored by it:
 * the guard keeps judging the held value (element 10 C3), so the form the customer sees cannot allow a confirmation the row could not
 * compose (element 05 RULE-8, element 11 §1).
 */
@Service
@Transactional
class CheckoutProcessService {

    private final CheckoutProcessRepository checkouts;
    private final OfferContentRead offers;
    private final DeliveryMethods deliveryMethods;
    private final DeliveryMethodsPolicy policies;
    private final PaymentConfirmations payments;
    private final OrderIntake fulfilment;
    private final BasketArchive baskets;
    private final CustomerData customers;
    private final LastRecipientStore lastRecipients;
    private final Clock clock;

    CheckoutProcessService(CheckoutProcessRepository checkouts, OfferContentRead offers,
            DeliveryMethods deliveryMethods, DeliveryMethodsPolicy policies, PaymentConfirmations payments,
            OrderIntake fulfilment, BasketArchive baskets, CustomerData customers, LastRecipientStore lastRecipients,
            Clock clock) {
        this.checkouts = checkouts;
        this.offers = offers;
        this.deliveryMethods = deliveryMethods;
        this.policies = policies;
        this.payments = payments;
        this.fulfilment = fulfilment;
        this.baskets = baskets;
        this.customers = customers;
        this.lastRecipients = lastRecipients;
        this.clock = clock;
    }

    /**
     * Element 11 §1's answer: the whole checkout, re-priced, with the guard's verdict computed for this very read.
     *
     * @param basketId   the basket the checkout is keyed by
     * @param customerId the token's subject, which the checkout must carry (D68)
     * @return the whole view, reading nothing twice
     */
    @Transactional(readOnly = true)
    CheckoutView view(String basketId, String customerId) {
        return viewOf(held(basketId, customerId));
    }

    /**
     * Element 11 §2: the one delivery replaced whole — the method must be offered, its destination must fit it and element 09 must
     * not exclude it for this content (element 04 RULE-1/RULE-3, element 09 M1–M4, D21).
     *
     * @param basketId   the basket the checkout is keyed by
     * @param customerId the token's subject (D68)
     * @param command    the method the customer chose and the destination it goes to
     * @return the whole view, re-priced with the chosen price as the delivery (D16)
     */
    CheckoutView chooseDelivery(String basketId, String customerId, ChooseDelivery command) {
        CheckoutProcessEditor checkout = openEditor(basketId, customerId);
        CheckoutProcess held = checkout.toSnapshot();
        DeliveryMethod method = offeredMethodOf(command.methodCode());
        ensureFeasible(verdictOf(held, command));
        checkout.chooseDelivery(choiceOf(method, command.location(), held.recipient()));
        checkouts.save(checkout);
        return viewOf(checkout.toSnapshot());
    }

    /**
     * Element 11 §3: the recipient and its invoice block replaced whole, then written to the CRM best effort (D14, D12,
     * element 05 RULE-4).
     *
     * @param basketId   the basket the checkout is keyed by
     * @param customerId the token's subject (D68) and the customer the contact block belongs to
     * @param command    the four recipient components and the invoice block, all as the page sent them
     * @return the whole view with {@code recipient} populated
     */
    CheckoutView saveRecipient(String basketId, String customerId, SaveRecipient command) {
        CheckoutProcessEditor checkout = openEditor(basketId, customerId);
        checkout.saveRecipient(command.asRecipient());
        checkouts.save(checkout);
        reportContact(customerId, checkout.toSnapshot().recipient());
        return viewOf(checkout.toSnapshot());
    }

    /**
     * Element 11 §4: the guarded action, in one transaction and in the order the element fixes.
     *
     * <p><strong>{@code 201} is fulfilment's fact, not the checkout's state.</strong> The status states whether <em>this call created
     * the order</em>, which is what the intake's {@code duplicate} answers: {@code 201} when it did, {@code 200} when fulfilment
     * replayed a stored {@code orderHash} or when this checkout was already {@code ordered} and answered from its own row. A retry of a
     * {@code confirmed} checkout whose first call did land is therefore a {@code 200} with {@code duplicate: true}, exactly like
     * element 02 VIEW-24's repeat (element 11 §Idempotency, RULE-12).
     *
     * @param basketId   the basket the checkout is keyed by
     * @param customerId the token's subject (D68)
     * @param revision   the revision the page was rendered from, which makes "all that matching" true (element 03 RULE-5)
     * @return the order, the guard's refusal or fulfilment's answer — never a second order (RULE-12)
     */
    ConfirmationOutcome confirm(String basketId, String customerId, long revision) {
        CheckoutProcessEditor checkout = editorOf(basketId, customerId);
        CheckoutProcess held = checkout.toSnapshot();
        if (held.state() == CheckoutState.ordered) {
            return ConfirmationOutcome.accepted(confirmationOf(held, true), false);
        }
        return held.state() == CheckoutState.open ? frozen(checkout, held, revision) : handOver(checkout);
    }

    private ConfirmationOutcome frozen(CheckoutProcessEditor checkout, CheckoutProcess held, long revision) {
        ensureNotOlderThanHeld(held, revision);
        Repriced repriced = repriced(held);
        ensureTheTotalIsTheQuotedOne(held, repriced.repricing());
        GuardVerdict verdict = CheckoutGuard.decide(guardStateOf(held, repriced));
        if (!verdict.allowed()) {
            return ConfirmationOutcome.notReady(verdict);
        }
        return frozenWith(checkout, held, repriced);
    }

    private ConfirmationOutcome frozenWith(CheckoutProcessEditor checkout, CheckoutProcess held, Repriced repriced) {
        Money total = repriced.repricing().repricedTotals().totalWithDelivery();
        PaymentConfirmation payment = confirmThePayment(held, total);
        Order order = OrderComposition.compose(held, repriced.repricing(), payment, Instant.now(clock));
        checkout.confirm(order.orderHash(), DocumentOrderBodyRepository.stored(order), order.placedAt(), payment.amount());
        checkouts.save(checkout);
        return handOver(checkout);
    }

    private ConfirmationOutcome handOver(CheckoutProcessEditor checkout) {
        Order frozen = DocumentOrderBodyRepository.read(checkout.toSnapshot().orderBody());
        Intake intake;
        try {
            intake = fulfilment.accept(frozen);
        } catch (ShoppingException didNotAccept) {
            return afterTheFreeze(checkout, didNotAccept);
        }
        return ordered(checkout, frozen, intake);
    }

    private ConfirmationOutcome ordered(CheckoutProcessEditor checkout, Order order, Intake intake) {
        checkout.markOrdered(intake.processingId(), intake.state());
        CheckoutProcess held = checkout.toSnapshot();
        baskets.archive(new ArchivedBasket(held.basketId(), held.checkoutId(), Instant.now(clock)));
        lastRecipients.remember(held.customerId(), held.recipient());
        checkouts.save(checkout);
        reportOrdered(held, order);
        return ConfirmationOutcome.accepted(confirmationOf(held, intake.duplicate()), !intake.duplicate());
    }

    private ConfirmationOutcome afterTheFreeze(CheckoutProcessEditor checkout, ShoppingException didNotAccept) {
        if (didNotAccept.error() == ShoppingException.Error.FULFILMENT_REFUSED) {
            checkout.release();
            checkouts.save(checkout);
        } else if (didNotAccept.error() != ShoppingException.Error.FULFILMENT_UNAVAILABLE) {
            throw didNotAccept;
        }
        return ConfirmationOutcome.refused(didNotAccept);
    }

    private CheckoutView viewOf(CheckoutProcess checkout) {
        Repriced repriced = repriced(checkout);
        return new CheckoutView(checkout.basketId(), checkout.checkoutId(), checkout.state(), checkout.revision(),
                checkout.currency(), repriced.repricing().lines(), repriced.repricing().repricedTotals(),
                checkout.paidTotal(), orderOf(checkout), CheckoutView.DifferenceView.of(repriced.repricing().difference()),
                deliveryOptionsOf(repriced.verdicts()), deliveryOf(checkout.delivery()), recipientOf(checkout),
                guardOf(checkout, repriced));
    }

    private Repriced repriced(CheckoutProcess checkout) {
        Handover handover = checkout.handover();
        Repricing repricing = CheckoutRepricing.reprice(handover, answersOf(handover),
                chargedFor(checkout.delivery()));
        return new Repriced(repricing, policies.decide(
                MethodRequest.of(deliveryMethods.methods(), handover, requestedOf(checkout.delivery()))));
    }

    /**
     * Element 14's read, one call per selected offer: the shared port answers one offer at a time, so a batch is as many calls as
     * it has rows (element 14 §Port).
     *
     * @param handover the accepted payload, whose rows name the offers
     * @return one answer per row, in the handover's order
     */
    private List<OfferAnswer> answersOf(Handover handover) {
        return handover.selection().stream().map(line -> answerOf(line.offerId())).toList();
    }

    /**
     * One read, and the one place this slice catches its failure: the port declares {@link OfferUnreadable}, so what a failed read
     * means is decided here and not by a type a slice owns (element 13 RULE-2) — element 08 then turns the reason into the line's
     * own state.
     */
    private OfferAnswer answerOf(String offerId) {
        try {
            return offers.read(offerId)
                    .map(content -> OfferAnswer.answered(offerId, content))
                    .orElseGet(() -> OfferAnswer.absent(offerId));
        } catch (OfferUnreadable unreadable) {
            return OfferAnswer.unreadable(offerId, unreadable.reason());
        }
    }

    /**
     * Element 08's third input: the charge the page showed. Only its {@code price} is read there (RP-2, D16), and that price is the
     * frozen choice's own — copied at the choice and never re-read from the catalogue, so a configuration change after the render
     * cannot move a total nobody re-chose ({@link DeliveryChoice#price()}, element 04 RULE-9). The configured entry supplies the rest
     * of the value; a code the configuration has since retired is charged at what the customer chose.
     */
    private DeliveryMethod chargedFor(DeliveryChoice choice) {
        if (choice == null) {
            return null;
        }
        return deliveryMethods.method(choice.methodCode())
                .map(configured -> chargedAs(configured, choice))
                .orElseGet(() -> new DeliveryMethod(choice.methodCode(), choice.methodCode(), catalogueKindOf(choice),
                        choice.price(), null, true, choice.methodCode(), List.of()));
    }

    private static DeliveryMethod chargedAs(DeliveryMethod configured, DeliveryChoice choice) {
        return new DeliveryMethod(configured.code(), configured.name(), configured.kind(), choice.price(),
                configured.listPrice(), configured.enabled(), configured.promise(), configured.eligibilityContent());
    }

    private static CheckoutView.OrderView orderOf(CheckoutProcess checkout) {
        return checkout.state() == CheckoutState.open ? null : orderViewOf(checkout, false);
    }

    private static CheckoutView.OrderView orderViewOf(CheckoutProcess checkout, boolean duplicate) {
        return new CheckoutView.OrderView(checkout.orderHash(), checkout.placedAt(),
                new CheckoutView.FulfilmentView(checkout.processingId(), checkout.fulfilmentState(), duplicate));
    }

    private List<CheckoutView.DeliveryOptionView> deliveryOptionsOf(MethodVerdicts verdicts) {
        return deliveryMethods.methods().stream()
                .map(method -> optionOf(method, verdictOf(verdicts, method.code())))
                .toList();
    }

    private static CheckoutView.DeliveryOptionView optionOf(DeliveryMethod method, MethodVerdict verdict) {
        return new CheckoutView.DeliveryOptionView(method.code(), method.name(), method.kind(), method.price(),
                method.listPrice(), method.promise(), verdict.feasible(), verdict.reason());
    }

    private static CheckoutView.DeliveryView deliveryOf(DeliveryChoice choice) {
        if (choice == null) {
            return null;
        }
        return new CheckoutView.DeliveryView(choice.methodCode(), choice.price(),
                new CheckoutView.LocationView(kindOf(choice), choice.location().pointId(), choice.location().address()));
    }

    private CheckoutView.RecipientView recipientOf(CheckoutProcess checkout) {
        return checkout.recipient() != null
                ? CheckoutView.RecipientView.of(checkout.recipient())
                : prefillOf(checkout.customerId()).map(CheckoutView.RecipientView::of).orElse(null);
    }

    /**
     * Element 05 RULE-1: the customer's last used recipient first, the CRM read only when that store answers nothing — one source
     * answers one prefill and the two are never merged (RULE-8). Neither answer is stored, so the next visit is the only thing this
     * affects.
     */
    private Optional<RecipientPrefill> prefillOf(String customerId) {
        Optional<RecipientPrefill> remembered = lastRecipients.recipientOf(customerId).map(RecipientPrefill::remembered);
        return remembered.isPresent() ? remembered : readFromTheCrm(customerId);
    }

    /** The CRM read is best effort by construction: its one refusal is a logged fault and an empty block, never a failed read. */
    private Optional<RecipientPrefill> readFromTheCrm(String customerId) {
        try {
            return RecipientPrefill.read(customers.getCustomerData(customerId));
        } catch (ShoppingException crmDidNotAnswer) {
            keepGoingAfter(crmDidNotAnswer);
            return Optional.empty();
        }
    }

    private static CheckoutView.GuardView guardOf(CheckoutProcess checkout, Repriced repriced) {
        GuardVerdict verdict = checkout.state() == CheckoutState.open
                ? CheckoutGuard.decide(guardStateOf(checkout, repriced))
                : GuardVerdict.allowedVerdict();
        return new CheckoutView.GuardView(verdict.allowed(), verdict.reasons(), verdict.missing());
    }

    private static GuardState guardStateOf(CheckoutProcess checkout, Repriced repriced) {
        return new GuardState(repriced.repricing().lines(), checkout.delivery(), repriced.verdicts(),
                checkout.recipient(), invoicingOf(checkout.recipient()));
    }

    private static GuardState.Invoicing invoicingOf(Recipient recipient) {
        return recipient == null
                ? new GuardState.Invoicing(false, null, null)
                : new GuardState.Invoicing(recipient.invoicing().needed(), recipient.invoicing().buyerName(),
                        recipient.invoicing().nip());
    }

    private static Optional<MethodRequest.Requested> requestedOf(DeliveryChoice choice) {
        return choice == null ? Optional.empty() : Optional.of(MethodRequest.Requested.of(choice));
    }

    private MethodVerdict verdictOf(CheckoutProcess checkout, ChooseDelivery command) {
        ChooseDelivery.Location location = command.location();
        MethodRequest.Requested requested = new MethodRequest.Requested(command.methodCode(),
                new MethodRequest.Location(kindOf(location.kind()), location.pointId()));
        return verdictOf(policies.decide(
                MethodRequest.of(deliveryMethods.methods(), checkout.handover(), Optional.of(requested))),
                command.methodCode());
    }

    private static MethodVerdict verdictOf(MethodVerdicts verdicts, String methodCode) {
        return verdicts.rows().stream()
                .filter(row -> row.methodCode().equals(methodCode))
                .findFirst()
                .orElseGet(() -> MethodVerdict.excluded(methodCode, MethodVerdict.METHOD_UNKNOWN));
    }

    private DeliveryMethod offeredMethodOf(String methodCode) {
        return deliveryMethods.method(methodCode)
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.DELIVERY_METHOD_UNKNOWN, methodCode));
    }

    private static void ensureFeasible(MethodVerdict verdict) {
        if (!verdict.feasible()) {
            throw refusalOf(verdict);
        }
    }

    private static ShoppingException refusalOf(MethodVerdict verdict) {
        return switch (verdict.reason()) {
            case MethodVerdict.METHOD_UNKNOWN ->
                    new ShoppingException(ShoppingException.Error.DELIVERY_METHOD_UNKNOWN, verdict.methodCode());
            case MethodVerdict.LOCATION_REQUIRED ->
                    new ShoppingException(ShoppingException.Error.DELIVERY_LOCATION_MISSING, verdict.methodCode());
            default -> new ShoppingException(ShoppingException.Error.DELIVERY_METHOD_NOT_FEASIBLE,
                    verdict.methodCode(), verdict.reason());
        };
    }

    private static DeliveryChoice choiceOf(DeliveryMethod method, ChooseDelivery.Location location,
            Recipient recipient) {
        return new DeliveryChoice(method.code(), method.price(), destinationOf(method, location, recipient));
    }

    /**
     * The one destination of the choice: a point method takes the point id the body named, an address method takes the recipient's
     * own address — which is why it cannot be chosen before a recipient exists (element 04 RULE-4, D14); {@link DeliveryChoice}
     * refuses the pair that names no place.
     */
    private static DeliveryChoice.Location destinationOf(DeliveryMethod method,
            ChooseDelivery.Location location, Recipient recipient) {
        return method.kind() == DeliveryMethodKind.point
                ? new DeliveryChoice.Location(location.pointId(), null)
                : new DeliveryChoice.Location(null, recipient == null ? null : recipient.address());
    }

    private static DeliveryMethodKind kindOf(ChooseDelivery.Kind kind) {
        return kind == ChooseDelivery.Kind.PICKUP_POINT ? DeliveryMethodKind.point
                : DeliveryMethodKind.address;
    }

    private static DeliveryMethodKind catalogueKindOf(DeliveryChoice choice) {
        return choice.goesToAPoint() ? DeliveryMethodKind.point : DeliveryMethodKind.address;
    }

    private static OrderLocation.Kind kindOf(DeliveryChoice choice) {
        return choice.goesToAPoint() ? OrderLocation.Kind.PICKUP_POINT : OrderLocation.Kind.ADDRESS;
    }

    /**
     * Step 3: the re-priced total against the quoted one, refused so nobody confirms a number they never saw (element 03 RULE-5, Q23).
     *
     * <p><strong>What "quoted" can mean without a stored read.</strong> The number the customer's page showed is element 08's answer to
     * a read, and no read stores it — the row carries the handover, the two decisions and the freeze, nothing else (element 15), so the
     * baseline is reconstructed from the two amounts a render starts from: the handover's {@code productValue} and the frozen choice's
     * own {@code price} ({@link #quotedTotalsOf}). A price that moved between the handover and this confirm is therefore refused, which
     * is Q23's window. The residual is stated rather than hidden: a price that had already moved before the customer read the page is
     * refused too, because this side cannot tell the two windows apart, and the recovery is the one element 03 RULE-7 already provides —
     * the basket's next handover re-pulls the catalogue, its digest changes, and the checkout re-prices its handover in place (D25).
     * Storing the read's {@code repricedTotals} would close the residual and needs a column this element does not own (element 03
     * §Instance B depicts it stored; element 15's row does not carry it).
     */
    private static void ensureTheTotalIsTheQuotedOne(CheckoutProcess checkout, Repricing repricing) {
        Totals quoted = quotedTotalsOf(checkout);
        if (!sameAmount(repricing.repricedTotals().totalWithDelivery(), quoted.totalWithDelivery())) {
            throw new ShoppingException(ShoppingException.Error.PRICE_CHANGED,
                    CheckoutView.DifferenceView.of(differenceOf(repricing.repricedTotals(), quoted)));
        }
    }

    private static Totals quotedTotalsOf(CheckoutProcess checkout) {
        Totals handover = checkout.handover().totals();
        Money delivery = checkout.delivery() == null ? handover.delivery() : checkout.delivery().price();
        return new Totals(handover.productValue(), handover.discountValue(), delivery,
                handover.productValue().plus(delivery));
    }

    private static Difference differenceOf(Totals now, Totals quoted) {
        return new Difference(Difference.Movement.between(now.productValue(), quoted.productValue()),
                Difference.Movement.between(now.delivery(), quoted.delivery()),
                Difference.Movement.between(now.totalWithDelivery(), quoted.totalWithDelivery()));
    }

    /** Step 2: a page rendered from an older revision confirms nothing (RULE-3, element 03 RULE-5). */
    private static void ensureNotOlderThanHeld(CheckoutProcess checkout, long revision) {
        if (revision < checkout.revision()) {
            throw new ShoppingException(ShoppingException.Error.HANDOVER_STALE, checkout.basketId(), revision,
                    checkout.revision());
        }
    }

    /**
     * Step 5: the confirmation is asked for the re-priced total under the checkout's own idempotency reference (D36), and an answer
     * stating another amount is refused — exact fine-unit equality in the checkout's one currency, and no tolerance (D28, element 07
     * RULE-3). The comparison reads the two amounts, never the whole value: {@code kind} is a reporting fact of an amount and no part
     * of what a payment confirmed (D22).
     */
    private PaymentConfirmation confirmThePayment(CheckoutProcess checkout, Money total) {
        PaymentConfirmation confirmation = payments.confirm(
                new PaymentRequest(checkout.checkoutId(), total.amount(), total.currency()));
        if (!sameAmount(confirmation.amount(), total)) {
            throw new ShoppingException(ShoppingException.Error.PAYMENT_AMOUNT_MISMATCH, confirmation.amount(), total);
        }
        return confirmation;
    }

    /** Fine-unit equality in one currency — the only comparison this slice makes between two amounts (D28, RULE-6). */
    private static boolean sameAmount(Money one, Money other) {
        return one.amount() == other.amount() && one.currency().equals(other.currency());
    }

    private static CheckoutView.Confirmation confirmationOf(CheckoutProcess checkout, boolean duplicate) {
        return new CheckoutView.Confirmation(checkout.basketId(), checkout.checkoutId(), checkout.state(),
                orderViewOf(checkout, duplicate));
    }

    private void reportContact(String customerId, Recipient recipient) {
        try {
            customers.updateCustomerData(customerId, new Contact(recipient.name(), recipient.phone(),
                    recipient.address()));
        } catch (ShoppingException crmDidNotAnswer) {
            keepGoingAfter(crmDidNotAnswer);
        }
    }

    private void reportOrdered(CheckoutProcess checkout, Order order) {
        List<OrderedLine> lines = order.lines().stream()
                .map(line -> new OrderedLine(line.productNumber(), line.quantity()))
                .toList();
        try {
            customers.ordered(checkout.customerId(), new OrderedOrder(checkout.orderHash(), checkout.placedAt(),
                    checkout.processingId(), lines, checkout.paidTotal()));
        } catch (ShoppingException crmDidNotAnswer) {
            keepGoingAfter(crmDidNotAnswer);
        }
    }

    private static void keepGoingAfter(ShoppingException crmDidNotAnswer) {
        if (crmDidNotAnswer.error() != ShoppingException.Error.CRM_UNAVAILABLE) {
            throw crmDidNotAnswer;
        }
    }

    private CheckoutProcessEditor editorOf(String basketId, String customerId) {
        return checkouts.get(basketId)
                .filter(checkout -> checkout.toSnapshot().customerId().equals(customerId))
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.CHECKOUT_NOT_FOUND, basketId));
    }

    private CheckoutProcess held(String basketId, String customerId) {
        return editorOf(basketId, customerId).toSnapshot();
    }

    private CheckoutProcessEditor openEditor(String basketId, String customerId) {
        CheckoutProcessEditor checkout = editorOf(basketId, customerId);
        ensureOpen(checkout.toSnapshot());
        return checkout;
    }

    private static void ensureOpen(CheckoutProcess checkout) {
        if (checkout.state() != CheckoutState.open) {
            throw new ShoppingException(ShoppingException.Error.CHECKOUT_NOT_OPEN, checkout.basketId(),
                    checkout.state());
        }
    }

    /**
     * One re-pricing with the verdicts it was decided on: element 08's answer and element 09's rows for the same state, so the
     * guard (C2) and {@code deliveryOptions[]} read the one decision and nothing recomputes it (element 09 §Determinism).
     *
     * @param repricing element 08's per-line answer and totals
     * @param verdicts  element 09's rows for this content and this choice, in configured order
     */
    private record Repriced(Repricing repricing, MethodVerdicts verdicts) {

        private Repriced {
            Objects.requireNonNull(repricing, "repricing");
            Objects.requireNonNull(verdicts, "verdicts");
        }
    }
}
