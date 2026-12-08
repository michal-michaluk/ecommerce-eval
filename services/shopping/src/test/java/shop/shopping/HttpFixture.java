package shop.shopping;

import com.jayway.jsonpath.JsonPath;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

public class HttpFixture {

    public static final String SERVICE = "SCOPE_shopping-service";

    private HttpFixture() {
    }

    public static MockHttpServletResponse asCustomer(MockMvc mvc, String customerId,
            MockHttpServletRequestBuilder request) throws Exception {
        return perform(mvc, request, Scopes.CUSTOMER, customerId);
    }

    public static MockHttpServletResponse asCustomerOnChannel(MockMvc mvc, String customerId, String channel,
            MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(jwt()
                        .authorities(new SimpleGrantedAuthority(Scopes.CUSTOMER))
                        .jwt(token -> token.subject(customerId).claim("channel", channel))))
                .andReturn().getResponse();
    }

    public static MockHttpServletResponse asService(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return perform(mvc, request, SERVICE, "service");
    }

    public static MockHttpServletResponse anonymous(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    public static String aCustomer() {
        return "C-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public static String body(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString();
    }

    public static Object json(MockHttpServletResponse response, String jsonPath) throws Exception {
        return JsonPath.read(body(response), jsonPath);
    }

    private static MockHttpServletResponse perform(MockMvc mvc, MockHttpServletRequestBuilder request, String scope,
            String subject) throws Exception {
        return mvc.perform(request.with(jwt()
                        .authorities(new SimpleGrantedAuthority(scope))
                        .jwt(token -> token.subject(subject))))
                .andReturn().getResponse();
    }
}
