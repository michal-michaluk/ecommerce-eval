package shop.fulfillment;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

import shop.fulfillment.kernel.FulfillmentException;

@RestControllerAdvice
class FulfillmentErrorAdvice {

    private static final String DUPLICATED_LINE = "lines.productNumber";

    private static final String POSITION_NOT_FOUND = "POSITION_NOT_FOUND";

    private static final String ON_HOLD = "ON_HOLD";

    private static final String NOT_STARTED = "NOT_STARTED";

    private static final String ISSUES_REMAIN = "ISSUES_REMAIN";

    private static final String ACTOR_NOT_ALLOWED = "ACTOR_NOT_ALLOWED";

    private static final String NOT_READY = "NOT_READY";

    @ExceptionHandler(FulfillmentException.class)
    ResponseEntity<Object> refused(FulfillmentException failure) {
        return switch (failure.error()) {
            case ORDER_INCOMPLETE, ORDER_LINE_DUPLICATE -> incomplete(failure);
            case PROCESSING_NOT_FOUND, POSITION_UNKNOWN, ISSUE_UNKNOWN, ISSUE_ID_MALFORMED -> notFound(failure);
            case ASSIGNMENT_REFUSED, HOLD_REFUSED -> conflict(decision(failure));
            case READINESS_REFUSED -> notReady(failure);
            case ORDER_HASH_CONFLICT, POSITION_NOT_PICKED -> conflict(failure.error().name());
            case ACTOR_NOT_ALLOWED, ISSUE_NOT_REPORTED_BY_ASSIGNEE -> conflict(ACTOR_NOT_ALLOWED);
            case WORK_IS_ON_HOLD -> conflict(ON_HOLD);
            case WORK_NOT_STARTED -> conflict(NOT_STARTED);
            case ISSUES_REMAIN -> issuesRemain(failure);
            default -> throw failure;
        };
    }

    private static ResponseEntity<Object> incomplete(FulfillmentException failure) {
        if (failure.error() == FulfillmentException.Error.ORDER_LINE_DUPLICATE) {
            return ResponseEntity.status(422)
                    .body(new Incomplete(FulfillmentException.Error.ORDER_INCOMPLETE.name(), List.of(DUPLICATED_LINE)));
        }
        return ResponseEntity.status(422).body(new Incomplete(failure.error().name(), strings(failure)));
    }

    private static ResponseEntity<Object> notFound(FulfillmentException failure) {
        String code = failure.error() == FulfillmentException.Error.POSITION_UNKNOWN
                ? POSITION_NOT_FOUND
                : failure.error().name();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new Reason(code, null, null));
    }

    private static ResponseEntity<Object> notReady(FulfillmentException failure) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Reason(NOT_READY, strings(failure), null));
    }

    private static ResponseEntity<Object> issuesRemain(FulfillmentException failure) {
        int openIssues = failure.details().stream()
                .filter(Integer.class::isInstance)
                .map(Integer.class::cast)
                .findFirst()
                .orElse(0);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Reason(ISSUES_REMAIN, null, openIssues));
    }

    private static ResponseEntity<Object> conflict(String code) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Reason(code, null, null));
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(FulfillmentException failure) {
        return failure.details().stream()
                .filter(List.class::isInstance)
                .map(detail -> (List<String>) detail)
                .findFirst()
                .orElse(List.of());
    }

    private static String decision(FulfillmentException failure) {
        return failure.details().stream()
                .filter(Enum.class::isInstance)
                .map(detail -> ((Enum<?>) detail).name())
                .findFirst()
                .orElseGet(() -> failure.error().name());
    }

    record Incomplete(String error, List<String> missing) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Reason(String error, List<String> reasons, Integer openIssues) {
    }
}
