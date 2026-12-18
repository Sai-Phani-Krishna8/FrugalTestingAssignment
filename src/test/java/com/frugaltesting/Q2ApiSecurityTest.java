
package com.frugaltesting;

import com.frugaltesting.common.HashUtil;
import com.frugaltesting.q2.BookingMockServer;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

public class Q2ApiSecurityTest {

    @Test
    void testCryptographicReplayAttack() throws Exception {

        System.out.println(
                "========== Q2 API SECURITY TEST START =========="
        );

        try (BookingMockServer server =
                     new BookingMockServer()) {

            String baseUrl = server.getBaseUrl();

            String token = server.getAuthToken();

            // STEP 1: Create a booking.

            String createPayload = """
                {
                    "guestName": "Sai Krishna",
                    "nights": 2,
                    "totalPrice": 5000
                }
                """;

            Response createResponse = given()
                    .baseUri(baseUrl)
                    .contentType(ContentType.JSON)
                    .header("Authorization", "Bearer " + token)
                    .body(createPayload)
                    .when()
                    .post("/booking");

            createResponse.then().statusCode(201);

            int bookingId = createResponse.jsonPath()
                    .getInt("bookingId");

            assertTrue(bookingId > 0);

            System.out.println(
                    "[POST] HTTP " + createResponse.statusCode()
            );

            System.out.println(
                    "[POST] Booking ID extracted: " + bookingId
            );

            // STEP 2: Prepare booking update payload.

            String updatePayload = """
                {
                    "guestName": "Sai Krishna",
                    "nights": 4,
                    "totalPrice": 10000
                }
                """;

            // STEP 3: Generate localized timestamp.

            String timestamp = OffsetDateTime.now(
                    ZoneId.of("Asia/Kolkata")
            ).format(
                    DateTimeFormatter.ISO_OFFSET_DATE_TIME
            );

            // STEP 4: Generate SHA-256 idempotency key.

            String idempotencyKey = HashUtil.sha256(
                    updatePayload + "|" + timestamp
            );

            assertEquals(64, idempotencyKey.length());

            System.out.println(
                    "[CRYPTO] Timestamp: " + timestamp
            );

            System.out.println(
                    "[CRYPTO] SHA-256 key: " + idempotencyKey
            );

            String endpoint = "/booking/" + bookingId;

            // Prepare both requests before executing them
            // to minimize overhead inside the replay window.

            RequestSpecification authenticatedRequest =
                    given()
                            .baseUri(baseUrl)
                            .contentType(ContentType.JSON)
                            .header("Authorization", "Bearer " + token)
                            .header("X-Idempotency-Key", idempotencyKey)
                            .body(updatePayload);

            RequestSpecification replayRequest =
                    given()
                            .baseUri(baseUrl)
                            .contentType(ContentType.JSON)
                            .header("X-Idempotency-Key", idempotencyKey)
                            .body(updatePayload);

            // STEP 5: Execute authenticated PUT.

            Response firstPut =
                    authenticatedRequest.put(endpoint);

            long firstCompletion = System.nanoTime();

            // STEP 6: Immediately replay the identical request.
            // Authentication header is deliberately omitted.

            Response replayResponse =
                    replayRequest.put(endpoint);

            // Both client and mock server execute in the same JVM,
            // allowing direct monotonic timestamp comparison.

            long replayArrival = server.getReplayArrivalNanos();

            double replayDelayMs =
                    (replayArrival - firstCompletion) / 1_000_000.0;

            System.out.println(
                    "[PUT] Authenticated response: HTTP "
                            + firstPut.statusCode()
            );

            System.out.println(
                    "[REPLAY] Response: HTTP "
                            + replayResponse.statusCode()
            );

            // STEP 7: Report security bypass if observed.

            if (
                    replayResponse.statusCode() >= 200 &&
                            replayResponse.statusCode() < 300
            ) {

                System.err.println(
                        "[HIGH-RISK SECURITY VULNERABILITY]"
                );

                System.err.println(
                        "Unauthenticated replay returned a "
                                + "successful response using a cached "
                                + "idempotency key."
                );

                System.err.println(
                        "Potential authorization bypass."
                );

                fail("Unauthenticated replay was accepted");
            }

            // STEP 8: Validate authenticated update.

            assertEquals(200, firstPut.statusCode());

            assertEquals(
                    bookingId,
                    firstPut.jsonPath().getInt("bookingId")
            );

            assertEquals(
                    4,
                    firstPut.jsonPath().getInt("booking.nights")
            );

            // STEP 9: Validate replay security.

            assertEquals(401, replayResponse.statusCode());

            assertTrue(
                    server.isReplayAuthMissing(),
                    "Authorization header was not removed"
            );

            assertEquals(
                    updatePayload,
                    server.getReplayBody(),
                    "Replay payload differs from original"
            );

            assertEquals(
                    idempotencyKey,
                    server.getReplayKey(),
                    "Replay idempotency key differs"
            );

            assertTrue(
                    replayDelayMs >= 0 &&
                            replayDelayMs <= 500,
                    "Replay request exceeded 500 ms window"
            );

            System.out.printf(
                    "[TIMING] Replay arrived after %.2f ms%n",
                    replayDelayMs
            );

            System.out.println(
                    "[PASS] Identical payload and key confirmed"
            );

            System.out.println(
                    "[PASS] Replay executed within 500 ms"
            );

            System.out.println(
                    "[PASS] Unauthorized replay rejected"
            );

            // STEP 10: Additional authenticated replay test.
            // Verify that legitimate idempotency works.

            Response validDuplicate = given()
                    .baseUri(baseUrl)
                    .contentType(ContentType.JSON)
                    .header("Authorization", "Bearer " + token)
                    .header("X-Idempotency-Key", idempotencyKey)
                    .body(updatePayload)
                    .put(endpoint);

            assertEquals(200, validDuplicate.statusCode());

            assertEquals(
                    firstPut.asString(),
                    validDuplicate.asString()
            );

            System.out.println(
                    "[PASS] Authenticated duplicate returned "
                            + "the cached response"
            );

            // STEP 11: Reuse the same key with a modified body.

            Response conflict = given()
                    .baseUri(baseUrl)
                    .contentType(ContentType.JSON)
                    .header("Authorization", "Bearer " + token)
                    .header("X-Idempotency-Key", idempotencyKey)
                    .body("""
                    {
                        "guestName": "Sai Krishna",
                        "nights": 10,
                        "totalPrice": 25000
                    }
                    """)
                    .put(endpoint);

            assertEquals(409, conflict.statusCode());

            System.out.println(
                    "[PASS] Conflicting payload rejected: HTTP 409"
            );

            // STEP 12: Verify one actual database-style mutation.

            assertEquals(1, server.getUpdateCount());

            System.out.println(
                    "[PASS] Actual booking mutations: "
                            + server.getUpdateCount()
            );

            System.out.println(
                    "========== ALL Q2 ASSERTIONS PASSED =========="
            );
        }
    }
}
