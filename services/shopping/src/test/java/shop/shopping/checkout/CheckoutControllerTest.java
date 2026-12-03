package shop.shopping.checkout;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.routesOf;

/**
 * Element 11 §1–§3 over the real chain: the whole view one render consumes, the two whole-block replacements and their refusals, the
 * read-only shape of a checkout whose order exists, and the two authentication answers no route repeats (element 07 §Auth).
 *
 * <p>The goldens are element 11's own: one handover row of {@code OF-1001}, the two configured delivery entries and the amounts the
 * element's example adds up to — {@code 99890} of product value, the handover's {@code 9990} rate before a method is chosen and the
 * difference {@code same} on every part. Choosing the point method then lowers the delivery to its configured {@code 0}, which is
 * element 08 RP-2 and D16 rather than a discount, and the guard's {@code missing[]} names the block the customer has not filled yet
 * (D37).
 *
 * <p>The frozen and ordered reads assert what element 11 §1 fixes for those states: {@code order} present with fulfilment nested and
 * {@code duplicate: false}, {@code guard.ready: true} with both lists empty because nothing re-consults C1–C5 once an order exists,
 * and both {@code PATCH} routes answering {@code 422 CHECKOUT_NOT_OPEN} while the same delivery still renders (D27, D35).
 */
@IntegrationTest
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutControllerTest {

    private static final String ADDRESS_LOCATION = """
            "location": { "kind": "ADDRESS" }""";

    @Autowired
    WebApplicationContext context;

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    CheckoutApiFixture.Ports.Policies policies;

    @Autowired
    CheckoutApiFixture.Ports.Crm customers;

    @Autowired
    CheckoutApiFixture.Ports.Offers offers;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;

    @BeforeEach
    void aRouteChainOverTheCustomersCheckout() {
        mvc = routesOf(context);
        offers.forget();
        policies.forget();
        customers.forget();
        jdbc.update("delete from last_recipient");
    }

    @Test
    void answersTheWholeViewOfAnOpenCheckout() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", BASKET_ID));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "basketId": "B-7f3a",
                  "checkoutId": "CO-3f7a91c4",
                  "state": "open",
                  "revision": 7,
                  "currency": "PLN",
                  "lines": [
                    {
                      "offerId": "OF-1001", "productNumber": "OF-1001", "name": "LEGO Star Wars X-Wing",
                      "seller": "UGREEN_POLSKA", "quantity": 1,
                      "handoverPrice": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                      "currentPrice": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                      "discount": { "amount": 0, "currency": "PLN", "kind": "discount" },
                      "lineTotal": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                      "state": "repriced"
                    }
                  ],
                  "repricedTotals": {
                    "productValue": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                    "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
                    "delivery": { "amount": 9990, "currency": "PLN", "kind": "charge" },
                    "totalWithDelivery": { "amount": 109880, "currency": "PLN", "kind": "charge" }
                  },
                  "paidTotal": null,
                  "order": null,
                  "difference": {
                    "productValue": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
                    "delivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
                    "totalWithDelivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } }
                  },
                  "deliveryOptions": [
                    {
                      "methodCode": "ALLEGRO_ONE_BOX", "name": "Allegro Delivery", "kind": "point",
                      "price": { "amount": 0, "currency": "PLN", "kind": "charge" },
                      "listPrice": { "amount": 10490, "currency": "PLN", "kind": "charge" },
                      "promise": "dostawa jutro – kup do 17:50",
                      "feasible": true, "reason": null
                    },
                    {
                      "methodCode": "COURIER", "name": "Kurier", "kind": "address",
                      "price": { "amount": 14990, "currency": "PLN", "kind": "charge" },
                      "listPrice": null,
                      "promise": "dostawa 1–2 dni robocze",
                      "feasible": true, "reason": null
                    }
                  ],
                  "delivery": null,
                  "recipient": null,
                  "guard": { "ready": false, "reasons": ["DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING"], "missing": ["recipient"] }
                }
                """);
    }

    @Test
    void choosesTheDeliveryAndAnswersTheRepricedWholeView() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = CheckoutApiFixture.asCustomer(mvc, patch("/checkouts/{basketId}/delivery",
                BASKET_ID).contentType(APPLICATION_JSON).content("""
                { "methodCode": "ALLEGRO_ONE_BOX", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
                """));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "state": "open",
                  "delivery": {
                    "methodCode": "ALLEGRO_ONE_BOX",
                    "price": { "amount": 0, "currency": "PLN", "kind": "charge" },
                    "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" }
                  },
                  "repricedTotals": {
                    "productValue": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                    "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
                    "delivery": { "amount": 0, "currency": "PLN", "kind": "charge" },
                    "totalWithDelivery": { "amount": 99890, "currency": "PLN", "kind": "charge" }
                  },
                  "difference": {
                    "productValue": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
                    "delivery": { "direction": "cheaper", "amount": { "amount": 9990, "currency": "PLN" } },
                    "totalWithDelivery": { "direction": "cheaper", "amount": { "amount": 9990, "currency": "PLN" } }
                  },
                  "guard": { "ready": false, "reasons": ["RECIPIENT_MISSING"], "missing": ["recipient"] }
                }
                """);
        assertThat(HttpFixture.body(response)).contains("\"kind\":\"PICKUP_POINT\"")
                .doesNotContain("\"address\":");
    }

    @Test
    void refusesAMethodTheConfigurationDoesNotOffer() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = chooseDelivery("""
                { "methodCode": "INPOST_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
                """);

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "DELIVERY_METHOD_UNKNOWN", "methodCode": "INPOST_LOCKER" }
                """);
    }

    @Test
    void refusesAChoiceWhoseDestinationDoesNotMatchItsMethod() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = chooseDelivery("""
                { "methodCode": "COURIER", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
                """);

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "DELIVERY_LOCATION_MISSING", "methodCode": "COURIER" }
                """);
    }

    @Test
    void refusesAnAddressMethodBeforeTheRecipientExists() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = chooseDelivery("""
                { "methodCode": "COURIER", %s }
                """.formatted(ADDRESS_LOCATION));

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "DELIVERY_LOCATION_MISSING", "methodCode": "COURIER" }
                """);
    }

    @Test
    void neverWritesTheDestinationMemberTheChosenKindDoesNotUse() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());

        String body = HttpFixture.body(CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", BASKET_ID)));

        assertThat(body).contains("\"kind\":\"ADDRESS\"").doesNotContain("\"pointId\":");
    }

    @Test
    void refusesAMethodThePolicyExcludesForThisContent() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        policies.excludes(CheckoutProcessFixture.COURIER);

        MockHttpServletResponse response = chooseDelivery("""
                { "methodCode": "COURIER", %s }
                """.formatted(ADDRESS_LOCATION));

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "DELIVERY_METHOD_NOT_FEASIBLE", "methodCode": "COURIER", "reason": "CONTENT_NOT_ELIGIBLE" }
                """);
    }

    @Test
    void savesTheRecipientAndAnswersItWhole() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = saveRecipient(aRecipientBody());

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "state": "open",
                  "recipient": {
                    "name": "Celina Klient",
                    "phone": "+48504773082",
                    "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  },
                  "guard": { "ready": false, "reasons": ["DELIVERY_NOT_CHOSEN"], "missing": [] }
                }
                """);
        assertThat(customers.contacts()).singleElement().satisfies(contact -> {
            assertThat(contact.name()).isEqualTo("Celina Klient");
            assertThat(contact.address().postalCode()).isEqualTo("54-621");
        });
    }

    @Test
    void keepsTheRouteWhenTheCrmDoesNotAnswer() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());
        customers.doesNotAnswer();

        MockHttpServletResponse response = saveRecipient(aRecipientBody());

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(customers.contacts()).isEmpty();
    }

    @Test
    void refusesAnInvoiceWithoutItsTaxId() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = saveRecipient("""
                {
                  "name": "Celina Klient",
                  "phone": "+48504773082",
                  "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
                  "invoice": { "needed": true, "buyerName": "Bottega sp. z o.o." }
                }
                """);

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "INVOICING_DATA_INCOMPLETE", "reasons": ["INVOICING_NIP_MISSING"], "missing": ["invoice.nip"] }
                """);
    }

    @Test
    void refusesABlankRecipientComponentAsAMalformedBody() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = saveRecipient("""
                {
                  "name": "Celina Klient",
                  "phone": " ",
                  "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
                  "invoice": { "needed": false }
                }
                """);

        assertThat(response.getStatus()).isEqualTo(400);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "errors": [ { "field": "phone", "message": "a recipient states a phone" } ] }
                """);
    }

    @Test
    void answersReadOnlyOnceTheOrderIsFrozen() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFrozenCheckout());

        MockHttpServletResponse response = CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", BASKET_ID));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "state": "confirmed",
                  "paidTotal": { "amount": 344750, "currency": "PLN", "kind": "charge" },
                  "order": {
                    "orderHash": "sha256:9f2c0a1b",
                    "placedAt": "2026-11-26T10:00:00Z",
                    "fulfilment": { "processingId": null, "state": null, "duplicate": false }
                  },
                  "delivery": {
                    "methodCode": "COURIER",
                    "price": { "amount": 14990, "currency": "PLN", "kind": "charge" },
                    "location": { "kind": "ADDRESS",
                      "address": { "street": "ul. Mineralna 5", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
                  },
                  "guard": { "ready": true, "reasons": [], "missing": [] }
                }
                """);
    }

    @Test
    void answersFulfilmentsStateOnceTheOrderIsOrdered() throws Exception {
        checkouts.save(CheckoutProcessFixture.anOrderedCheckout());

        MockHttpServletResponse response = CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", BASKET_ID));

        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "state": "ordered",
                  "order": {
                    "orderHash": "sha256:9f2c0a1b",
                    "fulfilment": { "processingId": "OP-2026-0001", "state": "pending", "duplicate": false }
                  }
                }
                """);
    }

    @Test
    void refusesBothWritesOnceTheOrderExists() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFrozenCheckout());

        MockHttpServletResponse delivery = chooseDelivery("""
                { "methodCode": "ALLEGRO_ONE_BOX", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
                """);
        MockHttpServletResponse recipient = saveRecipient(aRecipientBody());

        assertThat(delivery.getStatus()).isEqualTo(422);
        assertThat(recipient.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(delivery)).isExactlyLike("""
                { "error": "CHECKOUT_NOT_OPEN" }
                """);
        JsonAssert.assertThat(HttpFixture.body(recipient)).isExactlyLike("""
                { "error": "CHECKOUT_NOT_OPEN" }
                """);
    }

    @Test
    void answersABasketNoCheckoutWasEverOpenedFor() throws Exception {
        MockHttpServletResponse response = CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}",
                CheckoutApiFixture.BASKET_NOBODY_HANDED_OVER));

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "CHECKOUT_NOT_FOUND", "basketId": "B-nothing" }
                """);
    }

    @Test
    void refusesACallerWithoutAToken() throws Exception {
        assertThat(anonymous(get("/checkouts/{basketId}", BASKET_ID))).isEqualTo(401);
        assertThat(anonymous(patch("/checkouts/{basketId}/delivery", BASKET_ID).contentType(APPLICATION_JSON)
                .content("{}"))).isEqualTo(401);
        assertThat(anonymous(patch("/checkouts/{basketId}/recipient", BASKET_ID).contentType(APPLICATION_JSON)
                .content("{}"))).isEqualTo(401);
        assertThat(anonymous(post("/checkouts/{basketId}/confirmation", BASKET_ID).contentType(APPLICATION_JSON)
                .content("{}"))).isEqualTo(401);
    }

    @Test
    void refusesATokenWithoutTheCustomerScope() throws Exception {
        assertThat(HttpFixture.asService(mvc, get("/checkouts/{basketId}", BASKET_ID)).getStatus()).isEqualTo(403);
        assertThat(HttpFixture.asService(mvc, patch("/checkouts/{basketId}/delivery", BASKET_ID)
                .contentType(APPLICATION_JSON).content("{}")).getStatus()).isEqualTo(403);
        assertThat(HttpFixture.asService(mvc, patch("/checkouts/{basketId}/recipient", BASKET_ID)
                .contentType(APPLICATION_JSON).content("{}")).getStatus()).isEqualTo(403);
        assertThat(HttpFixture.asService(mvc, post("/checkouts/{basketId}/confirmation", BASKET_ID)
                .contentType(APPLICATION_JSON).content("{}")).getStatus()).isEqualTo(403);
    }

    private int anonymous(MockHttpServletRequestBuilder request) throws Exception {
        return HttpFixture.anonymous(mvc, request).getStatus();
    }

    private MockHttpServletResponse chooseDelivery(String body) throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, patch("/checkouts/{basketId}/delivery", BASKET_ID)
                .contentType(APPLICATION_JSON).content(body));
    }

    private MockHttpServletResponse saveRecipient(String body) throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, patch("/checkouts/{basketId}/recipient", BASKET_ID)
                .contentType(APPLICATION_JSON).content(body));
    }

    private static String aRecipientBody() {
        return """
                {
                  "name": "Celina Klient",
                  "phone": "+48504773082",
                  "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
                  "invoice": { "needed": false }
                }
                """;
    }
}
