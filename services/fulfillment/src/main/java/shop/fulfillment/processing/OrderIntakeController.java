package shop.fulfillment.processing;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class OrderIntakeController {

    private final OrderIntakeService orders;

    @PostMapping(path = "/orders", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    OrderIntakeView accept(@RequestBody @Valid OrderHandover handover, HttpServletResponse response) {
        OrderAcceptance acceptance = orders.accept(handover);
        response.setStatus(acceptance.duplicate() ? HttpStatus.OK.value() : HttpStatus.CREATED.value());
        return OrderIntakeView.of(acceptance);
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OrderIntakeView(String processingId, String state, Boolean duplicate) {

        static OrderIntakeView of(OrderAcceptance acceptance) {
            OrderProcessing processing = acceptance.processing();
            return new OrderIntakeView(processing.processingId().value(), processing.state().wireName(),
                    acceptance.duplicate() ? Boolean.TRUE : null);
        }
    }
}
