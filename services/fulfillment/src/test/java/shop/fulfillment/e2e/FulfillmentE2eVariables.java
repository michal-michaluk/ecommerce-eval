package shop.fulfillment.e2e;

import java.util.LinkedHashMap;
import java.util.Map;

final class FulfillmentE2eVariables {

    static final int APP_PORT = 18091;

    private FulfillmentE2eVariables() {
    }

    static Map<String, String> current() {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("BASE_URL", "http://localhost:" + APP_PORT);
        variables.put("shoppingToken", FulfillmentRealmFixture.token("shopping"));
        variables.put("employeeToken", FulfillmentRealmFixture.token("employee"));
        variables.put("otherEmployeeToken", FulfillmentRealmFixture.token("other-employee"));
        variables.put("resolverToken", FulfillmentRealmFixture.token("resolver"));
        variables.put("customerToken", FulfillmentRealmFixture.token("customer"));
        return variables;
    }
}
