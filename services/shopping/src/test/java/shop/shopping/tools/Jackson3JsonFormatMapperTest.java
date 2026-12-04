package shop.shopping.tools;

import org.hibernate.type.descriptor.java.StringJavaType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Jackson3JsonFormatMapperTest {

    private final Jackson3JsonFormatMapper mapper = new Jackson3JsonFormatMapper();
    private final StringJavaType strings = new StringJavaType();

    @Test
    void readsADocumentTheDriverPassedAsAString() {
        assertThat(mapper.fromString("\"a-json-value\"", strings, null)).isEqualTo("a-json-value");
    }

    @Test
    void readsADocumentTheDriverPassedAsAnotherBuffer() {
        assertThat(mapper.fromString(new StringBuilder("\"a-json-value\""), strings, null)).isEqualTo("a-json-value");
    }

    @Test
    void writesTheValueBackAsADocument() {
        assertThat(mapper.toString("a-json-value", strings, null)).isEqualTo("\"a-json-value\"");
    }

    @Test
    void refusesADocumentThatIsNotJson() {
        assertThatThrownBy(() -> mapper.fromString("not-json", strings, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Failed to deserialize JSON");
    }
}
