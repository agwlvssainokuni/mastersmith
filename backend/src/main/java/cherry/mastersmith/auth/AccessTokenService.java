/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.mastersmith.auth;

import cherry.mastersmith.common.security.TokenFailure;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.JWTParser;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import org.springframework.stereotype.Component;

/** アクセストークン（HS256 の JWT。主張は sub・iat・exp だけ。AUTH-040〜043）。 */
@Component
public class AccessTokenService {

    /** 発行したトークン。 */
    public record IssuedToken(String value, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedToken[***]";
        }
    }

    /** 検証の結果（成功なら userId、失敗なら failure）。 */
    public record Verification(Long userId, TokenFailure failure) {}

    private final MACSigner signer;
    private final MACVerifier verifier;
    private final AuthSettings settings;
    private final Clock clock;

    public AccessTokenService(AuthSettings settings, Clock clock) {
        try {
            byte[] key = settings.signingKey();
            this.signer = new MACSigner(key);
            this.verifier = new MACVerifier(key);
        } catch (JOSEException e) {
            throw new IllegalStateException("MASTERSMITH_AUTH_SIGNING_KEY cannot be used");
        }
        this.settings = settings;
        this.clock = clock;
    }

    public IssuedToken issue(long userId) {
        Instant iat = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant exp = iat.plus(settings.accessTokenTtl());
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(Long.toString(userId))
                .issueTime(Date.from(iat))
                .expirationTime(Date.from(exp))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("failed to sign access token");
        }
        return new IssuedToken(jwt.serialize(), exp);
    }

    /** 署名・方式・期限・sub を確かめる（利用者の有無と停止は呼び出し側）。 */
    public Verification verify(String token) {
        JWT parsed;
        try {
            parsed = JWTParser.parse(token);
        } catch (ParseException | RuntimeException e) {
            return new Verification(null, TokenFailure.TOKEN_MALFORMED);
        }
        if (!(parsed instanceof SignedJWT signed)
                || !JWSAlgorithm.HS256.equals(signed.getHeader().getAlgorithm())) {
            return new Verification(null, TokenFailure.TOKEN_INVALID);
        }
        try {
            if (!signed.verify(verifier)) {
                return new Verification(null, TokenFailure.TOKEN_INVALID);
            }
        } catch (JOSEException | RuntimeException e) {
            return new Verification(null, TokenFailure.TOKEN_INVALID);
        }
        JWTClaimsSet claims;
        try {
            claims = signed.getJWTClaimsSet();
        } catch (ParseException e) {
            return new Verification(null, TokenFailure.TOKEN_MALFORMED);
        }
        Date exp = claims.getExpirationTime();
        if (exp == null || !clock.instant().isBefore(exp.toInstant())) {
            return new Verification(null, TokenFailure.TOKEN_EXPIRED);
        }
        String sub = claims.getSubject();
        try {
            return new Verification(Long.parseLong(sub), null);
        } catch (NumberFormatException e) {
            return new Verification(null, TokenFailure.TOKEN_MALFORMED);
        }
    }
}
