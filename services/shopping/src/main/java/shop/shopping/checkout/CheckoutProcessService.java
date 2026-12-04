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

    @Transactional(readOnly = true)
    CheckoutView view(String basketId, String customerId) {
        return viewOf(held(basketId, customerId));
    }

    CheckoutView chooseDelivery(String basketId, String customerId, ChooseDelivery command) {
        CheckoutProcessEditor checkout = openEditor(basketId, customerId);
        CheckoutProcess held = checkout.toSnapshot();
        DeliveryMethod method = offeredMethodOf(command.methodCode());
        ensureFeasible(verdictOf(held, command));
        checkout.chooseDelivery(choiceOf(method, command.location(), held.recipient()));
        checkouts.save(checkout);
        return viewOf(checkout.toSnapshot());
    }

    CheckoutView saveRecipient(String basketId, String customerId, SaveRecipient command) {
        CheckoutProcessEditor checkout = openEditor(basketId, customerId);
        checkout.saveRecipient(command.asRecipient());
        checkouts.save(checkout);
        reportContact(customerId, checkout.toSnapshot().recipient());
        return viewOf(checkout.toSnapshot());
    }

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

    private List<OfferAnswer> answersOf(Handover handover) {
        return handover.selection().stream().map(line -> answerOf(line.offerId())).toList();
    }

    private OfferAnswer answerOf(String offerId) {
        try {
            return offers.read(offerId)
                    .map(content -> OfferAnswer.answered(offerId, content))
                    .orElseGet(() -> OfferAnswer.absent(offerId));
        } catch (OfferUnreadable unreadable) {
            return OfferAnswer.unreadable(offerId, unreadable.reason());
        }
    }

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

    private Optional<RecipientPrefill> prefillOf(String customerId) {
        Optional<RecipientPrefill> remembered = lastRecipients.recipientOf(customerId).map(RecipientPrefill::remembered);
        return remembered.isPresent() ? remembered : readFromTheCrm(customerId);
    }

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

    private static void ensureNotOlderThanHeld(CheckoutProcess checkout, long revision) {
        if (revision < checkout.revision()) {
            throw new ShoppingException(ShoppingException.Error.HANDOVER_STALE, checkout.basketId(), revision,
                    checkout.revision());
        }
    }

    private PaymentConfirmation confirmThePayment(CheckoutProcess checkout, Money total) {
        PaymentConfirmation confirmation = payments.confirm(
                new PaymentRequest(checkout.checkoutId(), total.amount(), total.currency()));
        if (!sameAmount(confirmation.amount(), total)) {
            throw new ShoppingException(ShoppingException.Error.PAYMENT_AMOUNT_MISMATCH, confirmation.amount(), total);
        }
        return confirmation;
    }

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

    private record Repriced(Repricing repricing, MethodVerdicts verdicts) {

        private Repriced {
            Objects.requireNonNull(repricing, "repricing");
            Objects.requireNonNull(verdicts, "verdicts");
        }
    }
}
