package shop.shopping.browsing;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public final class ProviderHttpFixture {

    public static final String OFFER = """
            {
              "identity": {
                "offer_number": "17215270927",
                "title": "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
                "brand": { "name": "UGREEN", "verified": false },
                "condition": "new",
                "breadcrumb": ["Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB"]
              },
              "variants": {
                "attributes": ["Kolor/Wzór", "Liczba portów"],
                "selected": ["Kolor/Wzór#1", "Liczba portów#5"],
                "offered": 14
              },
              "price": { "current": "85,67", "prior": null, "badge": "SMART" },
              "availability": "available",
              "stock": { "units": 9 },
              "seller": { "name": "Oficjalny sklep UGREEN", "account_type": "company", "recommends": "99,5" },
              "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
            }""";

    private static final String OUT_OF_STOCK_OFFER = """
            {
              "identity": { "offer_number": "OUT-0001", "title": "seeded out-of-stock offer" },
              "price": { "current": "19,99", "prior": null, "badge": null },
              "availability": "outOfStock",
              "stock": { "units": 0 },
              "seller": { "name": "seeded seller", "account_type": "company", "recommends": null },
              "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
            }""";

    public static final String CONFIGURATION = """
            {
              "version": 1,
              "country": "PL",
              "time_zone": "Europe/Warsaw",
              "granularity": "calendar_date",
              "quantile": "p50",
              "cap": "none",
              "weekend_days": ["SAT", "SUN"],
              "holidays": ["2026-11-11", "2026-12-24", "2026-12-25", "2026-12-26"],
              "default_lane": { "carrier": "DPD", "service": "smart" },
              "default_delivery_zone": "PL-domestic",
              "cutoffs": [
                { "warehouse": "WAW-1", "carrier": "DPD", "service": "standard", "time": "17:50" },
                { "warehouse": "WAW-1", "carrier": "DPD", "service": "smart", "time": "18:00" },
                { "warehouse": "KRK-1", "carrier": "INPOST", "service": "locker", "time": "15:00" }
              ],
              "transit": [
                { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
                { "carrier": "DPD", "service": "smart", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
                { "carrier": "INPOST", "service": "locker", "delivery_zone": "PL-domestic", "days": 2, "source": "configuration" },
                { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-remote", "days": 2, "source": "configuration" }
              ]
            }""";

    private static final String CATALOG_RESULT = """
            {
              "query": null,
              "total": 2000,
              "page": 1,
              "sort": "relevance",
              "facets": [
                { "group": "Stan", "value": "nowe", "count": 1916 },
                { "group": "Stan", "value": "odnowione", "count": 84 }
              ],
              "items": [
                { "offer_number": "17215270927", "title": "UGREEN Hub Adapter Stacja Revodok USB-C", "price": "85,67", "availability": "available" },
                { "offer_number": "15817326864", "title": "UGREEN Nexode Air 65W szara", "price": "97,93", "availability": "available" }
              ]
            }""";

    private static final String SEARCH_ALL = """
            {
              "query": "iPhone charger",
              "total": 2000,
              "page": 1,
              "sort": "relevance",
              "facets": [
                { "group": "Stan", "value": "nowe", "count": 1916 },
                { "group": "Stan", "value": "odnowione", "count": 84 }
              ],
              "items": [
                { "offer_number": "17215270927", "title": "UGREEN Hub Adapter Stacja Revodok USB-C", "price": "85,67", "availability": "available" }
              ]
            }""";

    private static final String SEARCH_NARROWED = """
            {
              "query": "iPhone charger",
              "total": 1916,
              "page": 1,
              "sort": "relevance",
              "facets": [
                { "group": "Stan", "value": "nowe", "count": 1916 },
                { "group": "Stan", "value": "odnowione", "count": 84 }
              ],
              "items": [
                { "offer_number": "17215270927", "title": "UGREEN Hub Adapter Stacja Revodok USB-C", "price": "85,67", "availability": "available" }
              ]
            }""";

    private static final String NO_RESULTS = """
            { "query": "iPhone charger", "total": 0, "page": 1, "sort": "relevance", "facets": [], "items": [] }""";

    private static final String OFFERS = "/offers/";

    private static final String CATALOG = "/catalog/";

    private static final String SEARCH = "/search";

    private static final String CONFIGURATION_ROUTE = "/delivery-time-configuration";

    private static final String COUNTRY = "PL";

    private static final String OFFER_NOT_FOUND = """
            { "code": "OFFER_NOT_FOUND", "offer_number": "%s" }""";

    private static final String NO_CONFIGURATION = """
            { "code": "NO_CONFIGURATION", "country": "%s" }""";

    private static final String NOT_FOUND = """
            { "code": "NOT_FOUND" }""";

    private static final String QUERY = "q";

    private static final String CONDITION = "stan";

    private static final String NEW = "nowe";

    private static final String JSON = "application/json";

    private static final int LEDGER_CAPACITY = 32;

    private final HttpServer server;

    private final AtomicInteger reads = new AtomicInteger();

    private final Deque<Call> calls = new ArrayDeque<>(LEDGER_CAPACITY);

    private ProviderHttpFixture(HttpServer server) {
        this.server = server;
    }

    public static ProviderHttpFixture starting() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ProviderHttpFixture provider = new ProviderHttpFixture(server);
            server.createContext("/", provider::answer);
            server.start();
            return provider;
        } catch (IOException noSocket) {
            throw new UncheckedIOException("the provider fixture could not listen", noSocket);
        }
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public int reads() {
        return reads.get();
    }

    public List<Call> calls() {
        return List.copyOf(calls);
    }

    public void forgetReads() {
        reads.set(0);
        calls.clear();
    }

    private void remember(Call call) {
        if (calls.size() == LEDGER_CAPACITY) {
            calls.removeFirst();
        }
        calls.addLast(call);
    }

    public void stop() {
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        reads.incrementAndGet();
        String path = exchange.getRequestURI().getPath();
        remember(new Call(exchange.getRequestMethod(), path));
        Map<String, String> parameters = parametersOf(exchange.getRequestURI().getRawQuery());
        if (path.startsWith(OFFERS)) {
            respond(exchange, offerOf(path.substring(OFFERS.length())));
        } else if (path.equals(CONFIGURATION_ROUTE)) {
            respond(exchange, configurationOf(parameters.get("country")));
        } else if (path.startsWith(CATALOG)) {
            respond(exchange, 200, CATALOG_RESULT);
        } else if (path.equals(SEARCH)) {
            respond(exchange, 200, searchOf(parameters));
        } else {
            respond(exchange, 404, NOT_FOUND);
        }
    }

    private static Answer offerOf(String offerNumber) {
        return switch (offerNumber) {
            case "17215270927" -> new Answer(200, OFFER);
            case "OUT-0001" -> new Answer(200, OUT_OF_STOCK_OFFER);
            default -> new Answer(404, OFFER_NOT_FOUND.formatted(offerNumber));
        };
    }

    private static Answer configurationOf(String country) {
        return COUNTRY.equals(country) ? new Answer(200, CONFIGURATION)
                : new Answer(404, NO_CONFIGURATION.formatted(country));
    }

    private static String searchOf(Map<String, String> parameters) {
        String facet = parameters.get(CONDITION);
        if (facet == null) {
            return SEARCH_ALL;
        }
        return NEW.equals(facet) ? SEARCH_NARROWED : NO_RESULTS;
    }

    private static Map<String, String> parametersOf(String rawQuery) {
        Map<String, String> parameters = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return parameters;
        }
        for (String pair : rawQuery.split("&")) {
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            parameters.put(decode(name), decode(value));
        }
        return parameters;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void respond(HttpExchange exchange, Answer answer) throws IOException {
        respond(exchange, answer.status(), answer.body());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("content-type", JSON);
        exchange.getResponseHeaders().add("content-length", Integer.toString(payload.length));
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream response = exchange.getResponseBody()) {
            response.write(payload);
        }
    }

    public record Call(String method, String path) {
    }

    private record Answer(int status, String body) {
    }
}
