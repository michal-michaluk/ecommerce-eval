package shop.fulfillment.issues;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class IssueDashboardController {

    private final IssueDashboardProjection dashboard;

    @GetMapping(path = "/issues", produces = APPLICATION_JSON_VALUE)
    IssuesPage list() {
        return new IssuesPage(dashboard.findOpen());
    }

    record IssuesPage(List<IssueDashboardEntry> items) {
    }
}
