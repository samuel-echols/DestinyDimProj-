package dd2r.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;

@Configuration
public class BungieOAuth2Config {

    @Value("${bungie.oauth2.client-id:}")
    private String clientId;

    @Value("${bungie.oauth2.client-secret:}")
    private String clientSecret;

    @Value("${bungie.oauth2.provider.authorization-uri}")
    private String authorizationUri;

    @Value("${bungie.oauth2.provider.token-uri}")
    private String tokenUri;

    @Value("${bungie.api-key}")
    private String bungieApiKey;

    @Bean
    @ConditionalOnExpression("!'${bungie.oauth2.client-id:}'.isEmpty() && !'${bungie.oauth2.client-secret:}'.isEmpty()")
    public ClientRegistrationRepository clientRegistrationRepository() {
        ClientRegistration bungie = ClientRegistration.withRegistrationId("bungie")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri(authorizationUri)
                .tokenUri(tokenUri)
                .userInfoUri("https://www.bungie.net/Platform/User/GetMembershipsForCurrentUser/")
                .userNameAttributeName("Response")
                .build();

        return new InMemoryClientRegistrationRepository(bungie);
    }


    @Bean
    @ConditionalOnExpression("!'${bungie.oauth2.client-id:}'.isEmpty() && !'${bungie.oauth2.client-secret:}'.isEmpty()")
    public OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> accessTokenResponseClient() {
        org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter tokenResponseConverter =
            new org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter();
        tokenResponseConverter.setAccessTokenResponseConverter(new BungieTokenResponseConverter());

        RestClient restClient = RestClient.builder()
            .defaultHeader("X-API-Key", bungieApiKey)
            .messageConverters(converters -> {
                converters.clear();
                converters.add(new org.springframework.http.converter.FormHttpMessageConverter());
                converters.add(tokenResponseConverter);
            })
            .build();

        RestClientAuthorizationCodeTokenResponseClient client = new RestClientAuthorizationCodeTokenResponseClient();
        client.setRestClient(restClient);

        return client;
    }

    @Bean
    @ConditionalOnExpression("!'${bungie.oauth2.client-id:}'.isEmpty() && !'${bungie.oauth2.client-secret:}'.isEmpty()")
    public OAuth2UserService<OAuth2UserRequest, OAuth2User> oauth2UserService() {
        DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();

        // Create a RestTemplate with an interceptor to add the X-API-Key header
        RestTemplate restTemplate = new RestTemplate();
        restTemplate.getInterceptors().add(new ClientHttpRequestInterceptor() {
            @Override
            public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
                request.getHeaders().add("X-API-Key", bungieApiKey);
                return execution.execute(request, body);
            }
        });

        delegate.setRestOperations(restTemplate);

        return new OAuth2UserService<OAuth2UserRequest, OAuth2User>() {
            @Override
            public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
                OAuth2User oauth2User = delegate.loadUser(userRequest);
                Map<String, Object> attributes = oauth2User.getAttributes();

                // Bungie wraps all API responses in a "Response" field
                // Extract it and flatten to make accessing user data easier
                @SuppressWarnings("unchecked")
                Map<String, Object> response = (Map<String, Object>) attributes.get("Response");

                if (response == null) {
                    // Fallback if Response is missing
                    response = attributes;
                }

                // Extract bungieNetUser to get the membershipId for the name attribute
                @SuppressWarnings("unchecked")
                Map<String, Object> bungieNetUser = (Map<String, Object>) response.get("bungieNetUser");

                String nameAttributeKey;
                if (bungieNetUser != null && bungieNetUser.containsKey("membershipId")) {
                    // Add bungieNetUser data to the top level for easier access
                    response.put("membershipId", bungieNetUser.get("membershipId"));
                    response.put("displayName", bungieNetUser.get("displayName"));
                    nameAttributeKey = "membershipId";

                    // Extract Destiny memberships
                    @SuppressWarnings("unchecked")
                    java.util.List<Map<String, Object>> destinyMemberships =
                            (java.util.List<Map<String, Object>>) response.get("destinyMemberships");

                    if (destinyMemberships != null && !destinyMemberships.isEmpty()) {
                        // Use the first Destiny membership
                        Map<String, Object> primaryMembership = destinyMemberships.get(0);
                        response.put("destinyMembershipId", primaryMembership.get("membershipId"));
                        response.put("membershipType", primaryMembership.get("membershipType"));
                        response.put("displayName", primaryMembership.get("displayName"));
                    }
                } else {
                    // Fallback to any available key
                    nameAttributeKey = response.keySet().iterator().next();
                }

                return new DefaultOAuth2User(
                        Collections.singleton(new SimpleGrantedAuthority("ROLE_USER")),
                        response,
                        nameAttributeKey
                );
            }
        };
    }
}
