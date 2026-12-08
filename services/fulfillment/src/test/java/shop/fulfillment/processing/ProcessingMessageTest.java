package shop.fulfillment.processing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessingMessageTest {

    @Test
    void carriesEveryComponentOfTheProcessingSnapshot() {
        OrderProcessing snapshot = AggregateFixture.anAssignedProcessing().toSnapshot();

        KafkaIntegration.ProcessingMessage message = KafkaIntegration.ProcessingMessage.from(snapshot);

        assertThat(message.processingId()).isEqualTo(snapshot.processingId());
        assertThat(message.order()).isEqualTo(snapshot.order());
        assertThat(message.orderHash()).isEqualTo(snapshot.orderHash());
        assertThat(message.assignee()).isEqualTo(snapshot.assignee());
        assertThat(message.state()).isEqualTo(snapshot.state());
        assertThat(message.heldState()).isEqualTo(snapshot.heldState());
        assertThat(message.positions()).isEqualTo(snapshot.positions());
        assertThat(message.parcelId()).isEqualTo(snapshot.parcelId());
        assertThat(message.issues()).isEqualTo(snapshot.issues());
    }
}
