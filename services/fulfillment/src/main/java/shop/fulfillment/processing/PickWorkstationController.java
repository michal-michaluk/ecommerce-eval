package shop.fulfillment.processing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class PickWorkstationController {

    private final PickWorkstationProjection workstations;

    @GetMapping(path = "/processing/{processingId}/pick-workstation", produces = APPLICATION_JSON_VALUE)
    PickWorkstation workstation(@PathVariable String processingId) {
        return workstations.findWorkstation(processingId);
    }
}
