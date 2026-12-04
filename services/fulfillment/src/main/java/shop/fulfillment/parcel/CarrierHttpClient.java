package shop.fulfillment.parcel;

import lombok.Builder;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.Address;
import shop.fulfillment.kernel.CarrierIdentity;
import shop.fulfillment.kernel.CarrierPort;
import shop.fulfillment.kernel.CollectionHandle;
import shop.fulfillment.kernel.CollectionRequest;
import shop.fulfillment.kernel.LabelDocument;
import shop.fulfillment.kernel.LabelRequest;
import shop.fulfillment.kernel.Leg;
import shop.fulfillment.kernel.LegObservation;
import shop.fulfillment.kernel.ParcelSequence;
import shop.fulfillment.kernel.Registration;
import shop.fulfillment.kernel.RegistrationRequest;
import shop.fulfillment.tools.JsonConfiguration;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PDF;

class CarrierHttpClient implements CarrierPort {

    private static final String PARCELS = "/parcels";
    private static final String PARCEL_LABEL = "/parcels/{waybill}/label";
    private static final String COLLECTIONS = "/collections";
    private static final String PARCEL_STATUS = "/parcels/{waybill}/status";
    private static final String WAYBILL = "waybill";

    private final RestClient http;
    private final Settings settings;

    CarrierHttpClient(RestClient http, Settings settings) {
        this.http = http;
        this.settings = settings;
    }

    @Override
    public Registration register(RegistrationRequest request) {
        RegistrationAnswer answer = post(uri(PARCELS), RegistrationBody.of(request), RegistrationAnswer.class);
        return new Registration(request.reference(), new CarrierIdentity(answer.waybill()),
                new ParcelSequence(answer.sequence(), answer.ofTotal()));
    }

    @Override
    public LabelDocument label(LabelRequest request) {
        byte[] document = http.get()
                .uri(labelUri(request))
                .header(HttpHeaders.AUTHORIZATION, settings.authorization())
                .accept(APPLICATION_PDF)
                .retrieve()
                .body(byte[].class);
        return new LabelDocument(document, request.format());
    }

    @Override
    public CollectionHandle requestCollection(CollectionRequest request) {
        CollectionAnswer answer = post(uri(COLLECTIONS),
                new CollectionBody(request.reference().value(), request.carrierIdentity().value()),
                CollectionAnswer.class);
        return new CollectionHandle(answer.handle());
    }

    @Override
    public List<LegObservation> status(CarrierIdentity identity) {
        StatusRow[] rows = http.get()
                .uri(uri(PARCEL_STATUS, identity.value()))
                .header(HttpHeaders.AUTHORIZATION, settings.authorization())
                .retrieve()
                .body(StatusRow[].class);
        return Arrays.stream(rows).map(CarrierHttpClient::observationOf).toList();
    }

    private static LegObservation observationOf(StatusRow row) {
        String raw = JsonConfiguration.OBJECT_MAPPER.writeValueAsString(row);
        return legOf(row.status())
                .map(leg -> new LegObservation(leg, row.occurredAt(), row.status(), raw))
                .orElseGet(() -> LegObservation.unmapped(row.occurredAt(), row.status(), raw));
    }

    private static Optional<Leg> legOf(String carrierStatus) {
        return switch (carrierStatus) {
            case "REGISTERED" -> Optional.of(Leg.L1);
            case "COLLECTED" -> Optional.of(Leg.L2);
            case "ASSIGNED_FOR_PICKUP" -> Optional.of(Leg.L3);
            case "PICKED_UP" -> Optional.of(Leg.L4);
            case "IN_SORTING_FACILITY" -> Optional.of(Leg.L5);
            case "DELIVERED_TO_CUSTOMER" -> Optional.of(Leg.L6);
            default -> Optional.empty();
        };
    }

    private URI uri(String path) {
        return UriComponentsBuilder.fromUriString(settings.url()).path(path).build().toUri();
    }

    private URI uri(String path, String variable) {
        return UriComponentsBuilder.fromUriString(settings.url()).path(path).buildAndExpand(variable).toUri();
    }

    private URI labelUri(LabelRequest request) {
        return UriComponentsBuilder.fromUriString(settings.url()).path(PARCEL_LABEL)
                .queryParam("format", request.format())
                .queryParam("layout", request.layout())
                .buildAndExpand(request.carrierIdentity().value()).toUri();
    }

    private <T> T post(URI uri, Object body, Class<T> type) {
        return http.post()
                .uri(uri)
                .contentType(APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, settings.authorization())
                .body(body)
                .retrieve()
                .body(type);
    }

    record Settings(String url, String token) {

        static final String PREFIX = "fulfillment.carrier";

        static Settings from(Environment configuration) {
            return new Settings(
                    configuration.getRequiredProperty(PREFIX + ".url"),
                    configuration.getRequiredProperty(PREFIX + ".token"));
        }

        String authorization() {
            return "Bearer " + token;
        }
    }

    @Builder
    record RegistrationBody(
            String reference,
            AddressBody sender,
            AddressBody receiver,
            String pickupPointId,
            int weightGrams,
            int ofTotal,
            String serviceCode,
            String cashOnDelivery,
            String declaredValue) {

        static RegistrationBody of(RegistrationRequest request) {
            return RegistrationBody.builder()
                    .reference(request.reference().value())
                    .sender(AddressBody.of(request.sender()))
                    .receiver(AddressBody.ofNullable(request.receiver()))
                    .pickupPointId(request.pickupPointId())
                    .weightGrams(request.weightGrams())
                    .ofTotal(request.ofTotal())
                    .serviceCode(request.serviceCode())
                    .cashOnDelivery(request.cashOnDelivery())
                    .declaredValue(request.declaredValue())
                    .build();
        }
    }

    record AddressBody(String street, String city, String postalCode, String country) {

        static AddressBody of(Address address) {
            return new AddressBody(address.street(), address.city(), address.postalCode(), address.country());
        }

        static AddressBody ofNullable(Address address) {
            return address == null ? null : of(address);
        }
    }

    record RegistrationAnswer(String waybill, int sequence, int ofTotal) {
    }

    record CollectionBody(String reference, String waybill) {
    }

    record CollectionAnswer(String handle) {
    }

    record StatusRow(String status, Instant occurredAt) {
    }
}
