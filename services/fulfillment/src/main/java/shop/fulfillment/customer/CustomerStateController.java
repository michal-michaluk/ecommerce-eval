package shop.fulfillment.customer;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class CustomerStateController {

    private final CustomerStateProjection states;

    @GetMapping(path = "/processing/{processingId}/state", produces = APPLICATION_JSON_VALUE)
    CustomerState state(@PathVariable String processingId) {
        return states.findState(processingId);
    }
}
