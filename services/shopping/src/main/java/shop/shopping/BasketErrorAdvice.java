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

@RestControllerAdvice
class BasketErrorAdvice {

    private static final Logger log = LoggerFactory.getLogger(BasketErrorAdvice.class);

    private static final String NOT_A_COMPONENT = " is not a component of this command";

    private static final String UNREADABLE_COMMAND = "the body does not read as this command";

    private static final String CONFIRM_AT = "confirm_at";

    private static final String A_LOCAL_DATE_TIME = "a probe names a local date time as 2026-12-02T17:40";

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

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Object> invalid(MethodArgumentNotValidException failure) {
        return malformed(failure.getBindingResult().getAllErrors().stream()
                .map(BasketErrorAdvice::complaintOf)
                .toList());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Object> unreadable(HttpMessageNotReadableException failure) {
        return malformed(List.of(complaintOf(failure)));
    }

    @ExceptionHandler(DateTimeParseException.class)
    ResponseEntity<Object> unreadableProbe(DateTimeParseException failure) {
        return malformed(List.of(new Complaint(CONFIRM_AT, A_LOCAL_DATE_TIME)));
    }

    private static ResponseEntity<Object> notFound(ShoppingException failure) {
        String identity = namedIdentity(failure);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                failure.error() == ShoppingException.Error.OFFER_NOT_FOUND
                        ? new Refusal(failure.error().name(), null, identity, null)
                        : new Refusal(failure.error().name(), identity, null, null));
    }

    private static ResponseEntity<Object> pageOutOfRange(ShoppingException failure) {
        List<Long> numbers = numbersOf(failure);
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new PageOutOfRange(failure.error().name(), detailAt(numbers, 0), detailAt(numbers, 1)));
    }

    private static ResponseEntity<Object> noResults(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new NoResults(failure.error().name(), appliedOf(failure)));
    }

    private static ResponseEntity<Object> staleHandover(ShoppingException failure) {
        log.warn("checkout turned a handover away, {}", failure.getMessage());
        List<Long> revisions = numbersOf(failure);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new StaleHandover(failure.error().name(), detailAt(revisions, 0), detailAt(revisions, 1)));
    }

    private static ResponseEntity<Object> incompleteInvoicing(ShoppingException failure) {
        List<List<String>> components = stringListsOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new MissingComponents(failure.error().name(), detailAt(components, 0), detailAt(components, 1)));
    }

    private static ResponseEntity<Object> methodRefused(ShoppingException failure) {
        List<String> values = stringsOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new MethodRefusal(failure.error().name(), detailAt(values, 0), detailAt(values, 1)));
    }

    private static ResponseEntity<Object> priceChanged(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new PriceChange(failure.error().name(), failure.details().getFirst()));
    }

    private static ResponseEntity<Object> paymentMismatch(ShoppingException failure) {
        List<Money> amounts = moneyOf(failure);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new PaymentMismatch(failure.error().name(), detailAt(amounts, 0), detailAt(amounts, 1)));
    }

    private static ResponseEntity<Object> fulfilmentRefused(ShoppingException failure) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new FulfilmentRefusal(failure.error().name(),
                detailAt(stringsOf(failure), 0), detailAt(stringListsOf(failure), 0)));
    }

    private static ResponseEntity<Object> unprocessable(ShoppingException failure) {
        return failure.error() == ShoppingException.Error.BLOCKED_BY_ITEMS
                ? blockedHandover(failure, blockedRowsOf(failure))
                : code(HttpStatus.UNPROCESSABLE_CONTENT, failure);
    }

    private static ResponseEntity<Object> blockedHandover(ShoppingException failure, List<HandoverRefusal> rows) {
        log.warn("basket {} cannot be handed over, blocked by {}", namedIdentity(failure), offerIdsOf(rows));
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(new Refusal(failure.error().name(), null, null, rows));
    }

    private static ResponseEntity<Object> lostRace(ShoppingException failure, HttpServletRequest request) {
        log.warn("basket {} lost an optimistic lock answering {} {}", namedIdentity(failure), request.getMethod(),
                request.getRequestURI());
        return code(HttpStatus.CONFLICT, failure);
    }

    private static ResponseEntity<Object> malformed(List<Complaint> complaints) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MalformedBody(complaints));
    }

    private static ResponseEntity<Object> unmapped(ShoppingException failure) {
        throw failure;
    }

    private static ResponseEntity<Object> code(HttpStatus status, ShoppingException failure) {
        return ResponseEntity.status(status).body(new Refusal(failure.error().name(), null, null, null));
    }

    private static ResponseEntity<Object> outage(HttpStatus status, ShoppingException failure) {
        log.warn("{} answers {}", failure.error().name(), status.value());
        return code(status, failure);
    }

    private static String namedIdentity(ShoppingException failure) {
        return stringsOf(failure).stream().findFirst().orElse(null);
    }

    private static <T> T detailAt(List<T> details, int position) {
        return position < details.size() ? details.get(position) : null;
    }

    private static List<String> stringsOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private static List<Long> numbersOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(Number.class::isInstance)
                .map(detail -> ((Number) detail).longValue())
                .toList();
    }

    private static List<Money> moneyOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(Money.class::isInstance)
                .map(Money.class::cast)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static List<List<String>> stringListsOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(List.class::isInstance)
                .map(detail -> (List<String>) detail)
                .toList();
    }

    private static Object appliedOf(ShoppingException failure) {
        return failure.details().stream().filter(List.class::isInstance).findFirst().orElse(null);
    }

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

    private static Complaint complaintOf(ObjectError violation) {
        return new Complaint(violation instanceof FieldError field ? field.getField() : null,
                violation.getDefaultMessage());
    }

    private static Complaint complaintOf(HttpMessageNotReadableException failure) {
        return failure.getCause() instanceof UnrecognizedPropertyException unknown
                ? new Complaint(unknown.getPropertyName(), unknown.getPropertyName() + NOT_A_COMPONENT)
                : new Complaint(propertyPathOf(failure.getCause()), UNREADABLE_COMMAND);
    }

    private static String propertyPathOf(Throwable cause) {
        String path = !(cause instanceof MismatchedInputException malformed)
                ? ""
                : malformed.getPath().stream()
                        .map(JacksonException.Reference::getPropertyName)
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining("."));
        return path.isEmpty() ? null : path;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Refusal(String error, String basketId, String offerId, List<HandoverRefusal> reasons) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PageOutOfRange(String error, Long page, Long pages) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record NoResults(String error, Object applied) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record StaleHandover(String error, Long revision, Long heldRevision) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MissingComponents(String error, List<String> reasons, List<String> missing) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MethodRefusal(String error, String methodCode, String reason) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PriceChange(String error, Object difference) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PaymentMismatch(String error, Money confirmed, Money total) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record FulfilmentRefusal(String error, String code, List<String> missing) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MalformedBody(List<Complaint> errors) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Complaint(String field, String message) {
    }
}
