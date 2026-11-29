package com.hotrecharge.app.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotrecharge.app.model.PurchaseState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProviderResultAdapterTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ProviderResultAdapter adapter = new ProviderResultAdapter();

    private HotV3Client.Result recharge(String json) throws Exception { return adapter.fromRecharge(mapper.readTree(json)); }

    @Test void airtimeSuccessIsConfirmedWithoutArtifacts() throws Exception {
        var r = recharge("{\"successful\":true,\"rechargeId\":182255554,\"amount\":1,\"message\":\"Recharge successful\",\"rechargeData\":{\"InitialBalance\":\"0\",\"FinalBalance\":\"1\"}}");
        assertEquals(PurchaseState.CONFIRMED_SUCCESS, r.state());
        assertEquals("182255554", r.providerId());
        assertNull(r.token());
        assertEquals("Recharge successful", r.message());
    }

    @Test void declineIsAFailureWithHotsMessage() throws Exception {
        var r = recharge("{\"successful\":false,\"rechargeId\":5,\"message\":\"Mobile Number not a prepaid subscriber\"}");
        assertEquals(PurchaseState.CONFIRMED_FAILURE, r.state());
        assertEquals("Mobile Number not a prepaid subscriber", r.message());
    }

    @Test void zesaTokenAndUnitsAreFoundByKeyAndFormatted() throws Exception {
        var r = recharge("{\"Successful\":true,\"RechargeId\":9,\"Message\":\"OK\",\"RechargeData\":{\"Token\":\"12345678901234567890\",\"KWH\":\"42.6\"}}");
        assertEquals("1234 5678 9012 3456 7890", r.token());
        assertEquals("42.6", r.units());
    }

    @Test void zesaTokenIsFoundByPatternWhenTheKeyIsUnknown() throws Exception {
        var r = recharge("{\"successful\":true,\"rechargeId\":9,\"message\":\"Your token is 1234-5678-9012-3456-7890\",\"rechargeData\":{}}");
        assertEquals("1234 5678 9012 3456 7890", r.token());
    }

    @Test void unrecognisedDetailsAreKeptInTheReceiptMessage() throws Exception {
        var r = recharge("{\"successful\":true,\"rechargeId\":9,\"message\":\"Done\",\"rechargeData\":{\"Reference\":\"ABC\",\"FinalBalance\":\"3\"}}");
        assertNull(r.token());
        assertEquals("Done Reference: ABC", r.message());
    }

    @Test void missingOrMalformedRepliesStayUnknown() throws Exception {
        assertEquals(PurchaseState.UNKNOWN, recharge("{}").state());
        assertEquals(PurchaseState.UNKNOWN, recharge("{\"successful\":true}").state());
        assertEquals(PurchaseState.UNKNOWN, adapter.fromRecharge(null).state());
    }

    @Test void lookupParsesTheOriginalReplyFromRawData() throws Exception {
        var wire = mapper.readTree("{\"transactionReference\":\"HR-1\",\"rawData\":\"{\\\"successful\\\":true,\\\"rechargeId\\\":77,\\\"message\\\":\\\"OK\\\"}\"}");
        var r = adapter.fromLookup(wire, mapper);
        assertEquals(PurchaseState.CONFIRMED_SUCCESS, r.state());
        assertEquals("77", r.providerId());
        assertEquals(PurchaseState.UNKNOWN, adapter.fromLookup(mapper.readTree("{\"rawData\":\"not json\"}"), mapper).state());
    }
}
