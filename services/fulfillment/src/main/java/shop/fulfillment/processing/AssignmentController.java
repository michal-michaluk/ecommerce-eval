package shop.fulfillment.processing;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class AssignmentController {

    private final AssignmentService assignments;

    @PostMapping(path = "/processing/{processingId}/assignment", produces = APPLICATION_JSON_VALUE)
    OrderAssignmentView claim(@PathVariable String processingId,
                              @RequestBody(required = false) @Valid AssignOrder command,
                              HttpServletResponse response) {
        OrderClaim claim = assignments.claim(processingId, caller());
        response.setStatus(claim.granted() ? HttpStatus.CREATED.value() : HttpStatus.OK.value());
        return OrderAssignmentView.of(claim.processing());
    }

    private static String caller() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    record OrderAssignmentView(String processingId, String state, String assignee) {

        static OrderAssignmentView of(OrderProcessing processing) {
            return new OrderAssignmentView(processing.processingId().value(), processing.state().wireName(),
                    processing.assignee());
        }
    }
}
