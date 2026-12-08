package shop.fulfillment.parcel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.LabelDocument;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.ParcelId;

@Repository
class DocumentParcelRepository implements ParcelRepository {

    private static final String MINTED_ID = "PCL-%d-%04d";

    private final ParcelRows parcels;
    private final LabelRows labels;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    DocumentParcelRepository(ParcelRows parcels, LabelRows labels, ApplicationEventPublisher publisher, Clock clock) {
        this.parcels = parcels;
        this.labels = labels;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    public Optional<ParcelEditor> get(ParcelId parcelId) {
        return parcels.findById(parcelId.value()).map(DocumentParcelRepository::rehydrate);
    }

    @Override
    public Optional<ParcelEditor> findByProcessing(String processingId) {
        return parcels.findByProcessingId(processingId).map(DocumentParcelRepository::rehydrate);
    }

    @Override
    public List<ParcelEditor> awaitingDelivery() {
        return parcels.findAllByLegStateNot(LegState.DELIVERED_TO_CUSTOMER.name()).stream()
                .map(DocumentParcelRepository::rehydrate)
                .toList();
    }

    @Override
    public ParcelId nextIdentity() {
        long number = Optional.ofNullable(parcels.nextIdentity()).orElse(1L);
        return new ParcelId(MINTED_ID.formatted(Year.now(clock).getValue(), number));
    }

    @Override
    @Transactional
    public void save(ParcelEditor parcel) {
        List<DomainEvent> emitted = eventsEmittedFrom(parcel);
        Parcel snapshot = parcel.toSnapshot();
        if (write(snapshot)) {
            publisher.publishEvent(snapshot);
        }
        emitted.forEach(event -> publisher.publishEvent(event));
    }

    @Override
    public Optional<LabelDocument> labelOf(ParcelId parcelId) {
        return labels.findById(parcelId.value()).map(ParcelLabelEntity::toDocument);
    }

    @Override
    public void storeLabel(ParcelId parcelId, LabelDocument label) {
        labels.save(labels.findById(parcelId.value())
                .orElseGet(() -> new ParcelLabelEntity(parcelId.value()))
                .set(label));
    }

    static List<DomainEvent> eventsEmittedFrom(ParcelEditor parcel) {
        List<DomainEvent> emitted = List.copyOf(parcel.events);
        parcel.events.clear();
        return emitted;
    }

    private static ParcelEditor rehydrate(ParcelEntity entity) {
        Parcel snapshot = entity.snapshot();
        return new ParcelEditor(snapshot.parcelId(), new ArrayList<>(), snapshot.processingId(),
                snapshot.reference(), snapshot.weightGrams(), snapshot.serviceCode(), snapshot.sequence(),
                snapshot.carrierIdentity(), new ArrayList<>(snapshot.legs()),
                new ArrayList<>(snapshot.unmappedPayloads()), snapshot.legState(), snapshot.collectionHandle());
    }

    private boolean write(Parcel snapshot) {
        Optional<ParcelEntity> stored = parcels.findById(snapshot.parcelId().value());
        boolean changed = stored.map(row -> !snapshot.equals(row.snapshot())).orElse(true);
        parcels.save(stored.orElseGet(() -> new ParcelEntity(snapshot.parcelId().value()))
                .setSnapshot(snapshot));
        return changed;
    }

    interface ParcelRows extends JpaRepository<ParcelEntity, String> {

        Optional<ParcelEntity> findByProcessingId(String processingId);

        List<ParcelEntity> findAllByLegStateNot(String legState);

        @Query(value = "select nextval('parcel_id_seq')", nativeQuery = true)
        Long nextIdentity();
    }

    interface LabelRows extends JpaRepository<ParcelLabelEntity, String> {
    }

    @Entity
    @Table(name = "parcel")
    static class ParcelEntity {

        @Id
        @Column(name = "parcel_id")
        private String parcelId;
        @Version
        private long version;
        @Column(name = "processing_id")
        private String processingId;
        @Column(name = "leg_state")
        private String legState;
        @JdbcTypeCode(SqlTypes.JSON)
        private Parcel snapshot;

        protected ParcelEntity() {
        }

        ParcelEntity(String parcelId) {
            this.parcelId = parcelId;
        }

        Parcel snapshot() {
            return snapshot;
        }

        ParcelEntity setSnapshot(Parcel snapshot) {
            this.snapshot = snapshot;
            this.processingId = snapshot.processingId().value();
            this.legState = snapshot.legState().name();
            return this;
        }
    }

    @Entity
    @Table(name = "parcel_label")
    static class ParcelLabelEntity {

        @Id
        @Column(name = "parcel_id")
        private String parcelId;
        @Column(name = "format")
        private String format;
        @Column(name = "document")
        private byte[] document;

        protected ParcelLabelEntity() {
        }

        ParcelLabelEntity(String parcelId) {
            this.parcelId = parcelId;
        }

        LabelDocument toDocument() {
            return new LabelDocument(document, format);
        }

        ParcelLabelEntity set(LabelDocument label) {
            this.format = label.format();
            this.document = label.bytes();
            return this;
        }
    }
}
