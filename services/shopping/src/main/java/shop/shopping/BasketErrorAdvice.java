package shop.shopping;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import shop.shopping.handover.HandoverRefusal;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * The one advice that turns a refusal into the wire (element 07 §Error contract, element 11 §Error advice, register D48): the
 * code the contract names for the failure, the status it gives it, and the domain values a client can branch on — never the
 * message, which is a log line ({@code http.rejection-status}).
 *
 * <p>It is <strong>one</strong> class for all three slices, because two advices on one exception type is an ambiguity Spring resolves
 * by bean order (element 11 §Error advice). The basket's envelope is unchanged — {@code error}, the identity a {@code 404} did
 * not find as {@code basketId} or {@code offerId}, and {@code reasons[]} as the rows that blocked a handover — and the checkout's
 * refusals add the shapes element 11 states, one record per shape: the two revisions a stale handover names, the method code a
 * delivery refusal carries with element 09's own reason beside it, element 08's three-part {@code difference}, the payment's
 * {@code confirmed} and {@code total}, and fulfilment's own {@code code} with the {@code missing[]} components. {@code reasons[]}
 * is an array of <em>objects</em> for {@code BLOCKED_BY_ITEMS}, because the client greys exactly the rows it names (D33, element
 * 01 §States), and an array of <em>strings</em> for {@code INVOICING_DATA_INCOMPLETE} (element 11 §3) — which is why the two
 * never share one record: the shapes never appear in one answer (element 11 §Guard reason codes). A refusal raised with fewer
 * details than its template names still answers its code — the body loses that one field, never the code, because an exception
 * thrown from inside this advice would answer an uncoded {@code 500}.
 *
 * <p>It owns every status the contract states, the {@code 400} included. The two authentication failures stay the framework's —
 * a missing token is {@code 401} and a missing scope {@code 403}, both with empty bodies — and so are {@code 406} and
 * {@code 415}, which describe the envelope rather than the command. A body or a probe the caller wrote is the one exception: a
 * violated constraint on the command record ({@code @Valid}), a body that does not read as the command and a {@code confirm_at}
 * no calendar time reads are all answered {@code 400} with element 07's {@code {"errors": [{"field", "message"}]}}, because the
 * framework's own error page reports the servlet's path and not the component the client has to fix.
 *
 * <p>The remaining statuses are the advice's too: {@code 404} for an identity nobody knows, {@code 422} for a command the service
 * refuses (the recorded deviation D44 — the contract of record writes it as {@code 422}, not as the doctrine's {@code 409}),
 * {@code 409} for a write that lost the race (D62 — retryable) and for a handover older than the one held (RULE-3), {@code 502}
 * for a fulfilment that refused the order — definite, so nothing was accepted and the checkout goes back to {@code open} (D38)
 * — and {@code 503} for an adapter that did not answer or for an offer nobody could read.
 *
 * <p>{@code CHECKOUT_FROZEN} answers {@code 422} in the same envelope as {@code BASKET_INACTIVE}: the refusal a handover earns on
 * {@code PATCH /baskets/{basketId}/checkout} once the checkout is {@code confirmed} or {@code ordered} (element 03 RULE-13,
 * element 15 §Change list, D29, D30). It borrows the basket's route because no checkout route carries a handover — checkout
 * invents no status for it.
 *
 * <p>The browsing slice answers here too, and declares no advice of its own: {@code OFFER_NOT_FOUND} for an offer nobody sells — the
 * basket's own code, because the fact is the same one — {@code PAGE_OUT_OF_RANGE} for the page the result set does not reach and
 * {@code NO_RESULTS} for a facet combination the provider answered with nothing, both {@code 404}, and {@code QUERY_REQUIRED} for a
 * search with no text at all, {@code 422} (element 05 RULE-1/RULE-3, element 11 RULE-2/RULE-3). {@code PAGE_OUT_OF_RANGE} carries the
 * page and the count the result set holds, so the client can walk back to a page that exists; {@code NO_RESULTS} carries the applied
 * facets as the search built them, because that object is the browsing slice's own and no slice type may cross into this advice.
 *
 * <p>Two refusals are absent on purpose. {@code CHECKOUT_NOT_READY} is not in the switch because it is not an error at all: the
 * guard raises no {@code Error} (element 10 rule 5), so the confirm handler renders the verdict as a {@code 422} with
 * {@code reasons[]} and {@code missing[]}. {@code CRM_UNAVAILABLE} is absent for the opposite reason: the CRM holds no veto, every
 * caller keeps going, and the refusal never reaches this advice (element 13 §Port).
 *
 * <p>Any other error the vocabulary holds is rethrown, so the framework answers {@code 500} without a message: an amount that
 * leaves the fine unit or a currency ISO-4217 does not know is nobody's refusal.
 *
 * <p>Three refusals are also an incident, and each is stated once here, where every answer passes: a write that lost the race —
 * retryable, and the only failure a {@code GET} can answer (D62) — with the basket and the route it lost on; a handover the
 * customer could not complete, with the basket and the offers that blocked it; and a handover checkout turned away as stale,
 * with both revisions. None of the three carries a token or a body.
 */
@RestControllerAdvice
class BasketErrorAdvice {

    private static final Logger log = LoggerFactory.getLogger(BasketErrorAdvice.class);

    private static final String NOT_A_COMPONENT = " is not a component of this command";

    private static final String UNREADABLE_COMMAND = "the body does not read as this command";

    private static final String CONFIRM_AT = "confirm_at";

    private static final String A_LOCAL_DATE_TIME = "a probe names a local date time as 2026-12-02T17:40";

    /**
     * One status and one body per refusal this service raises.
     *
     * @param failure the refusal
     * @param request the route that was answered, named on the one line a lost race costs an operator
     * @return the answer, or the same failure rethrown when the contract gives it no status
     */
    @ExceptionHandler(ShoppingException.class)
    ResponseEntity<Object> refused(ShoppingException failure, HttpServletRequest request) {
        return switch (failure.error()) {
            case BASKET_NOT_FOUND, OFFER_NOT_FOUND, CHECKOUT_NOT_FOUND -> notFound(failure);
            case PAGE_OUT_OF_RANGE -> pageOutOfRange(failure);
            case NO_RESULTS -> noResults(failure);
            case HANDOVER_STALE -> staleHandover(failure);
            case INVOICING_DATA_INCOMPLETE -> incompleteInvoicing(failure);
            case DELIVERY_METHOD_UNKNOWN, DELIVERY_LOCATION_MISSING, DELIVERY_METHOD_NOT_FEASIBLE -> methodRefused(failure);
            case PRICE_CHANGED -> priceChanged(failure);
            case PAYMENT_AMOUNT_MISMATCH -> paymentMismatch(failure);
            case FULFILMENT_REFUSED -> fulfilmentRefused(failure);
            case QUANTITY_NOT_POSITIVE, CURRENCY_MISMATCH, NOTHING_SELECTED, BLOCKED_BY_ITEMS, BASKET_INACTIVE,
                    OFFER_UNAVAILABLE, CHECKOUT_FROZEN, CHECKOUT_NOT_OPEN, PAYMENT_DECLINED, QUERY_REQUIRED -> unprocessable(failure);
            case CONCURRENT_MODIFICATION -> lostRace(failure, request);
            case OFFER_READ_UNAVAILABLE, PAYMENT_UNAVAILABLE, FULFILMENT_UNAVAILABLE ->
                    outage(HttpStatus.SERVICE_UNAVAILABLE, failure);
            default -> unmapped(failure);
        };
    }

    /**
     * {@code 400} for a command record the constraints refused: one complaint per violated component, each naming the rule the
     * component states rather than the annotation that checks it (a message written on the component, never the default one).
     *
     * @param failure the binding result with the violated constraints
     * @return element 07's {@code errors[]}
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Object> invalid(MethodArgumentNotValidException failure) {
        return malformed(failure.getBindingResult().getAllErrors().stream()
                .map(BasketErrorAdvice::complaintOf)
                .toList());
    }

    /**
     * {@code 400} for a body the command cannot take at all — a component it does not declare, a value it does not know, or
     * nothing that reads as JSON. An unknown component is refused rather than ignored ({@code http.rejection-status}): a typo in
     * a field name would otherwise drop the value the client meant to send, and the basket would answer {@code 200} to a
     * command it never received.
     *
     * @param failure the body that did not read, its cause naming the component where there is one
     * @return element 07's {@code errors[]}, one entry
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Object> unreadable(HttpMessageNotReadableException failure) {
        return malformed(List.of(complaintOf(failure)));
    }

    /**
     * {@code 400} for a {@code confirm_at} probe no calendar time reads — element 12 RULE-4's one parameter that is parsed rather
     * than bound, so a text like {@code yesterday} reaches no converter and would otherwise leave as an uncoded {@code 500}.
     *
     * <p>It is the caller's argument, so it is answered with the component to fix, exactly as a body that does not read is
     * ({@code http.rejection-status}). The two probes are the only place in this service a {@link DateTimeParseException} can leave:
     * the provider's own dates and times are refused where they are parsed, as an unreadable answer and not as the client's mistake.
     *
     * @param failure the text the probe refused, kept out of the wire body as every other parser's text is
     * @return element 07's {@code errors[]}, one entry naming {@code confirm_at}
     */
    @ExceptionHandler(DateTimeParseException.class)
    ResponseEntity<Object> unreadableProbe(DateTimeParseException failure) {
        return malformed(List.of(new Complaint(CONFIRM_AT, A_LOCAL_DATE_TIME)));
    }

    /**
     * {@code 404}: the identity the path or the body named — a basket, an offer, or the basket no checkout was ever opened for —
     * so a client can tell which of its arguments was wrong.
     */
    private static ResponseEntity<Object> notFound(ShoppingException failure) {
        String identity = namedIdentity(failure);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                failure.error() == ShoppingException.Error.OFFER_NOT_FOUND
                        ? new Refusal(failure.error().name(), null, identity, null)
                        : new Refusal(failure.error().name(), identity, null, null));
    }

    /**
     * {@code 404} for a page the result set does not reach: the page asked for and the count it holds. A clamp would answer a page
     * the customer never navigated to, and a bare code would not say how far past the end it went (element 05 RULE-1, element 10
     * RULE-2).
     */
    private static ResponseEntity<Object> pageOutOfRange(ShoppingException failure) {
        List<Long> numbers = numbersOf(failure);
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new PageOutOfRange(failure.error().name(), detailAt(numbers, 0), detailAt(numbers, 1)));
    }

    /**
     * {@code 404} for a facet combination the provider answered with nothing: the applied facets travel as the search built them,
     * because that object belongs to the browsing slice and no slice type crosses into this advice (element 05 RULE-3, element 11
     * RULE-2). A refusal raised without them still answers its code.
     */
    private static ResponseEntity<Object> noResults(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new NoResults(failure.error().name(), appliedOf(failure)));
    }

    /**
     * {@code 409} for the handover that arrived older than the one held: retryable in the sense that the customer's next read
     * answers the revision the page must be re-rendered from (RULE-3, D62's retry story). Both revisions are on the wire, because
     * a client cannot tell how far behind it is from the code alone.
     */
    private static ResponseEntity<Object> staleHandover(ShoppingException failure) {
        log.warn("checkout turned a handover away, {}", failure.getMessage());
        List<Long> revisions = numbersOf(failure);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new StaleHandover(failure.error().name(), detailAt(revisions, 0), detailAt(revisions, 1)));
    }

    /**
     * {@code 422} for an invoice the customer asked for and left incomplete: element 10's own reason markers first, then the
     * components they name, so one refusal says what to fix and which field carries it (element 10 C4, element 11 §3, D37).
     */
    private static ResponseEntity<Object> incompleteInvoicing(ShoppingException failure) {
        List<List<String>> components = stringListsOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new MissingComponents(failure.error().name(), detailAt(components, 0), detailAt(components, 1)));
    }

    /**
     * {@code 422} for a delivery method the configuration does not offer, one whose destination is absent or of the other kind,
     * or one element 09 excludes for this content — the method code always, element 09's own reason only when the policy gave
     * one (element 09 M1/M4, element 11 §2).
     */
    private static ResponseEntity<Object> methodRefused(ShoppingException failure) {
        List<String> values = stringsOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new MethodRefusal(failure.error().name(), detailAt(values, 0), detailAt(values, 1)));
    }

    /**
     * {@code 422} for the total that moved between the read the customer saw and the confirm: element 08's three-part difference
     * is carried whole and rendered by the transport, never summarised here (element 03 RULE-5, element 11 §4).
     */
    private static ResponseEntity<Object> priceChanged(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new PriceChange(failure.error().name(), failure.details().getFirst()));
    }

    /**
     * {@code 422} for a confirmation that states another amount than the re-priced total, both on the wire as money: the client
     * shows the pair, and nobody is charged either of them (element 07 RULE-3, D22).
     */
    private static ResponseEntity<Object> paymentMismatch(ShoppingException failure) {
        List<Money> amounts = moneyOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new PaymentMismatch(failure.error().name(), detailAt(amounts, 0), detailAt(amounts, 1)));
    }

    /**
     * {@code 502} for a fulfilment that refused the composed order: its own code and the components it named, so the page can
     * send the customer back to the field that refused the order — the order was not accepted, and the checkout returns to
     * {@code open} (element 12 §Answers, element 11 §4, D38).
     */
    private static ResponseEntity<Object> fulfilmentRefused(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new FulfilmentRefusal(failure.error().name(),
                detailAt(stringsOf(failure), 0), detailAt(stringListsOf(failure), 0)));
    }

    private static ResponseEntity<Object> unprocessable(ShoppingException failure) {
        return failure.error() == ShoppingException.Error.BLOCKED_BY_ITEMS
                ? blockedHandover(failure, blockedRowsOf(failure))
                : code(HttpStatus.UNPROCESSABLE_CONTENT, failure);
    }

    /**
     * The refusal an operator has to be able to find afterwards: a customer could not complete the purchase, and the only
     * evidence was a {@code 422} carrying the rows that refused it.
     */
    private static ResponseEntity<Object> blockedHandover(ShoppingException failure, List<HandoverRefusal> rows) {
        log.warn("basket {} cannot be handed over, blocked by {}", namedIdentity(failure), offerIdsOf(rows));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new Refusal(failure.error().name(), null, null, rows));
    }

    /**
     * The third refusal an operator has to find afterwards: a write that lost the race, which every route of this service can
     * answer — a {@code GET} included (D62) — and which the client is expected to retry. The route is what says which one.
     */
    private static ResponseEntity<Object> lostRace(ShoppingException failure, HttpServletRequest request) {
        log.warn("basket {} lost an optimistic lock answering {} {}", namedIdentity(failure), request.getMethod(),
                request.getRequestURI());
        return code(HttpStatus.CONFLICT, failure);
    }

    private static ResponseEntity<Object> malformed(List<Complaint> complaints) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MalformedBody(complaints));
    }

    /**
     * An error the contract gives no status: rethrown, so the framework answers {@code 500} without a message. What is left are
     * the value objects' own refusals and the CRM's, and the CRM's never reaches here — the adapter that raises it keeps going,
     * because the CRM holds no veto over a checkout (element 13 §Port, D11, D14).
     */
    private static ResponseEntity<Object> unmapped(ShoppingException failure) {
        throw failure;
    }

    private static ResponseEntity<Object> code(HttpStatus status, ShoppingException failure) {
        return ResponseEntity.status(status).body(new Refusal(failure.error().name(), null, null, null));
    }

    /**
     * {@code 503} — the three refusals whose cause is outside the customer's reach: an adapter that did not answer or an upstream
     * that rejected our credential (element 12 §Answers, element 14 §Failure). The one fault an operator can read without a
     * reproduction, which is why it is the only status this advice logs; the error's own message stays out of the line, because
     * the wire body carries no more than the code either.
     */
    private static ResponseEntity<Object> outage(HttpStatus status, ShoppingException failure) {
        log.warn("{} answers {}", failure.error().name(), status.value());
        return code(status, failure);
    }

    /** The offending identity, which every {@code 404} carries as its first string detail — the path segment the caller sent. */
    private static String namedIdentity(ShoppingException failure) {
        return stringsOf(failure).stream().findFirst().orElse(null);
    }

    /**
     * The detail the template names at one position, or {@code null} where the refusal carries none: a body that lost a field
     * still carries the code a client branches on, which is the one thing a refusal may never lose — an exception thrown from
     * inside this advice would answer an uncoded {@code 500} instead.
     */
    private static <T> T detailAt(List<T> details, int position) {
        return position < details.size() ? details.get(position) : null;
    }

    /** The string details of a refusal, in the order its template names them: the method code, the reason, fulfilment's code. */
    private static List<String> stringsOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    /** The numeric details of a refusal, in order — the two revisions a stale handover names, the page and its count. */
    private static List<Long> numbersOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(Number.class::isInstance)
                .map(detail -> ((Number) detail).longValue())
                .toList();
    }

    /** The money details of a refusal, in order — the amount a payment confirmed and the total it was compared with. */
    private static List<Money> moneyOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(Money.class::isInstance)
                .map(Money.class::cast)
                .toList();
    }

    /** The string-list details of a refusal, in order: element 10's reason markers and the components they name. */
    @SuppressWarnings("unchecked")
    private static List<List<String>> stringListsOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(List.class::isInstance)
                .map(detail -> (List<String>) detail)
                .toList();
    }

    /** The applied facets a {@code NO_RESULTS} carries, as the refusing slice built them, or {@code null} where it carries none. */
    private static Object appliedOf(ShoppingException failure) {
        return failure.details().stream().filter(List.class::isInstance).findFirst().orElse(null);
    }

    /** The rows a handover was blocked by, as the aggregate spelled them — the wire shape of {@code reasons[]}. */
    @SuppressWarnings("unchecked")
    private static List<HandoverRefusal> blockedRowsOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(List.class::isInstance)
                .map(detail -> (List<HandoverRefusal>) detail)
                .findFirst()
                .orElse(List.of());
    }

    private static List<String> offerIdsOf(List<HandoverRefusal> rows) {
        return rows.stream().map(HandoverRefusal::offerId).toList();
    }

    /**
     * One violated constraint as the wire reports it: the property path, and the rule the component states.
     *
     * <p>A rule about one component names that component. A rule about the relation between two of them — {@code scope item
     * names the offer it removes} — is a constraint on its own assertion, so the path it answers with is the assertion's name
     * ({@code offerNamed}, {@code subjectNamed}): the payload has no single component to blame, and naming one of the two would
     * send the client to the field it may have got right. A violation that names no property at all omits {@code field} rather
     * than reporting a Java type name.
     */
    private static Complaint complaintOf(ObjectError violation) {
        return new Complaint(violation instanceof FieldError field ? field.getField() : null,
                violation.getDefaultMessage());
    }

    /**
     * The one complaint a body that cannot be read produces: the component Jackson stopped at where it named one, and the rule
     * it broke otherwise — never the parser's own text, which says where in the body it stood, not what the client must change.
     */
    private static Complaint complaintOf(HttpMessageNotReadableException failure) {
        return failure.getCause() instanceof UnrecognizedPropertyException unknown
                ? new Complaint(unknown.getPropertyName(), unknown.getPropertyName() + NOT_A_COMPONENT)
                : new Complaint(propertyPathOf(failure.getCause()), UNREADABLE_COMMAND);
    }

    /** The dotted path of the value the body failed at — {@code items.offerId} — or {@code null} when it failed at the body. */
    private static String propertyPathOf(Throwable cause) {
        String path = !(cause instanceof MismatchedInputException malformed)
                ? ""
                : malformed.getPath().stream()
                        .map(JacksonException.Reference::getPropertyName)
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining("."));
        return path.isEmpty() ? null : path;
    }

    /**
     * The one value a client branches on, the identity a {@code 404} names, and the rows that blocked a handover.
     *
     * @param error    element 07's code
     * @param basketId the basket a {@code 404} did not find
     * @param offerId  the offer a {@code 404} did not find
     * @param reasons  the rows a {@code BLOCKED_BY_ITEMS} names, {@code null} for every other code
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Refusal(String error, String basketId, String offerId, List<HandoverRefusal> reasons) {
    }

    /**
     * Element 10's {@code 404}: the page the caller asked for and the count the result set holds, so the page can offer a page that
     * exists instead of the one that does not.
     *
     * @param error {@code PAGE_OUT_OF_RANGE}
     * @param page  the page the request named — absent only from a refusal raised without it
     * @param pages the count the result set holds — absent under the same condition
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PageOutOfRange(String error, Long page, Long pages) {
    }

    /**
     * Element 11 §3's {@code 404}: the facet fields the query applied, carried in the shape the search reported them in and never
     * re-derived here — {@code applied[]} is why the customer gets a way back instead of an empty list.
     *
     * @param error   {@code NO_RESULTS}
     * @param applied the applied facets, {@code [{group, value}]} as the slice built them — absent from a refusal raised without them
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record NoResults(String error, Object applied) {
    }

    /**
     * Element 11 §4's {@code 409}: how far behind the page is, so the client re-renders from the revision checkout holds.
     *
     * @param error        {@code HANDOVER_STALE}
     * @param revision     the revision the refused handover carried — absent only from a refusal raised without it
     * @param heldRevision the revision the checkout already holds — absent under the same condition
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record StaleHandover(String error, Long revision, Long heldRevision) {
    }

    /**
     * Element 11 §3's {@code 422}: element 10's reason markers and the payload paths of the components they refuse.
     *
     * @param error   {@code INVOICING_DATA_INCOMPLETE}
     * @param reasons element 10's markers, {@code INVOICING_BUYER_NAME_MISSING} or {@code INVOICING_NIP_MISSING}
     * @param missing the same components as payload paths of the request, {@code invoice.buyerName} or {@code invoice.nip}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MissingComponents(String error, List<String> reasons, List<String> missing) {
    }

    /**
     * Element 11 §2's {@code 422}: the method the customer chose and, when the policy gave one, element 09's own reason.
     *
     * @param error      {@code DELIVERY_METHOD_UNKNOWN}, {@code DELIVERY_LOCATION_MISSING} or {@code DELIVERY_METHOD_NOT_FEASIBLE}
     * @param methodCode the method the command named
     * @param reason     element 09's reason code, {@code null} where the refusal is not a policy verdict
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MethodRefusal(String error, String methodCode, String reason) {
    }

    /**
     * Element 11 §4's {@code 422}: element 08's difference, carried in the shape it was reported in and never re-derived here.
     *
     * @param error      {@code PRICE_CHANGED}
     * @param difference the three movements — {@code productValue}, {@code delivery}, {@code totalWithDelivery} — each a
     *                   direction and a non-negative amount
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PriceChange(String error, Object difference) {
    }

    /**
     * Element 11 §4's {@code 422}: the amount the payment confirmed and the total it was compared with, both as money.
     *
     * @param error     {@code PAYMENT_AMOUNT_MISMATCH}
     * @param confirmed the amount the payment confirmation stated
     * @param total     the re-priced total it had to equal
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PaymentMismatch(String error, Money confirmed, Money total) {
    }

    /**
     * Element 11 §4's {@code 502}: fulfilment's own code and the components it named as missing.
     *
     * @param error   {@code FULFILMENT_REFUSED}
     * @param code    {@code ORDER_INCOMPLETE}, {@code ORDER_HASH_CONFLICT} or {@code REQUEST_REJECTED}
     * @param missing one payload path per order part fulfilment refused
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record FulfilmentRefusal(String error, String code, List<String> missing) {
    }

    /**
     * Element 07's {@code 400} body: every component the command could not take, one entry each.
     *
     * @param errors one complaint per violated or undeclared component
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MalformedBody(List<Complaint> errors) {
    }

    /**
     * One component the command could not take.
     *
     * @param field   the property path the client points at, absent when the body was not a JSON object at all
     * @param message the rule the component states, never the annotation's own text and never the body that was sent
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Complaint(String field, String message) {
    }
}
