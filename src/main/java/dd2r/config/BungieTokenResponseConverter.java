package dd2r.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Custom converter for Bungie.net OAuth2 token responses.
 * Bungie returns tokens with standard OAuth2 field names (access_token, refresh_token, etc.)
 * but we need to ensure proper parsing and handling.
 */
public class BungieTokenResponseConverter implements Converter<Map<String, Object>, OAuth2AccessTokenResponse> {

    private static final String ACCESS_TOKEN = "access_token";
    private static final String TOKEN_TYPE = "token_type";
    private static final String EXPIRES_IN = "expires_in";
    private static final String REFRESH_TOKEN = "refresh_token";
    private static final String SCOPE = "scope";
    private static final String MEMBERSHIP_ID = "membership_id";

    @Override
    public OAuth2AccessTokenResponse convert(Map<String, Object> tokenResponseParameters) {
        String accessToken = (String) tokenResponseParameters.get(ACCESS_TOKEN);

        if (!StringUtils.hasText(accessToken)) {
            throw new IllegalArgumentException(
                "Missing or empty access_token in token response. Response keys: " + tokenResponseParameters.keySet() +
                ", Full response: " + tokenResponseParameters
            );
        }

        OAuth2AccessToken.TokenType tokenType = OAuth2AccessToken.TokenType.BEARER;
        if (tokenResponseParameters.containsKey(TOKEN_TYPE)) {
            String tokenTypeValue = (String) tokenResponseParameters.get(TOKEN_TYPE);
            if (StringUtils.hasText(tokenTypeValue)) {
                if ("bearer".equalsIgnoreCase(tokenTypeValue)) {
                    tokenType = OAuth2AccessToken.TokenType.BEARER;
                }
            }
        }

        long expiresIn = 0;
        if (tokenResponseParameters.containsKey(EXPIRES_IN)) {
            Object expiresInValue = tokenResponseParameters.get(EXPIRES_IN);
            if (expiresInValue instanceof Number) {
                expiresIn = ((Number) expiresInValue).longValue();
            } else if (expiresInValue instanceof String) {
                try {
                    expiresIn = Long.parseLong((String) expiresInValue);
                } catch (NumberFormatException e) {
                    // Ignore parsing error
                }
            }
        }

        Set<String> scopes = null;
        if (tokenResponseParameters.containsKey(SCOPE)) {
            String scope = (String) tokenResponseParameters.get(SCOPE);
            if (StringUtils.hasText(scope)) {
                scopes = Stream.of(scope.split(" "))
                    .filter(StringUtils::hasText)
                    .collect(Collectors.toSet());
            }
        }

        String refreshToken = (String) tokenResponseParameters.get(REFRESH_TOKEN);

        Map<String, Object> additionalParameters = new HashMap<>();
        for (Map.Entry<String, Object> entry : tokenResponseParameters.entrySet()) {
            String key = entry.getKey();
            if (!key.equals(ACCESS_TOKEN) &&
                !key.equals(TOKEN_TYPE) &&
                !key.equals(EXPIRES_IN) &&
                !key.equals(REFRESH_TOKEN) &&
                !key.equals(SCOPE)) {
                additionalParameters.put(key, entry.getValue());
            }
        }

        OAuth2AccessTokenResponse.Builder builder = OAuth2AccessTokenResponse
            .withToken(accessToken)
            .tokenType(tokenType);

        if (expiresIn > 0) {
            builder.expiresIn(expiresIn);
        }

        if (scopes != null) {
            builder.scopes(scopes);
        }

        if (StringUtils.hasText(refreshToken)) {
            builder.refreshToken(refreshToken);
        }

        if (!additionalParameters.isEmpty()) {
            builder.additionalParameters(additionalParameters);
        }

        return builder.build();
    }
}
