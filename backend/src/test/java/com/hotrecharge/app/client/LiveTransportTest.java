package com.hotrecharge.app.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotrecharge.app.dto.Contracts.User;
import com.hotrecharge.app.model.PurchaseState;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Synthetic documented-shape transport fixtures, not provider-approved live payloads. */
class LiveTransportTest {
    private final RestClient.Builder builder=RestClient.builder().baseUrl("https://ssl.hot.co.zw/api/v3");
    private final MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
    private final LiveHotV3Client client=new LiveHotV3Client(builder.build(),new ObjectMapper());
    private final HotV3Client.Credentials credentials=new HotV3Client.Credentials("provider-secret","refresh-secret",new User("account","","","0771234567",""));
    @Test void loginUsesDocumentedCredentialsAndKeepsProviderTokensBehindAdapter() {
        String token="header."+Base64.getUrlEncoder().withoutPadding().encodeToString("{\"AccountId\":\"123\",\"email\":\"demo@example.invalid\"}".getBytes(StandardCharsets.UTF_8))+".signature";
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/identity/login")).andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"AccessCode\":\"0771234567\",\"Password\":\"fixture-password\"}"))
            .andRespond(withSuccess("{\"token\":\""+token+"\",\"refreshToken\":\"new-refresh\"}",MediaType.APPLICATION_JSON));
        var result=client.login("0771234567","fixture-password");assertEquals("123",result.user().accountId());assertEquals("",result.user().firstName());server.verify();
    }
    @Test void refreshPostsTokenPairAndReplacesCredentials() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/identity/refresh")).andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"token\":\"provider-secret\",\"refreshToken\":\"refresh-secret\"}"))
            .andRespond(withSuccess("{\"token\":\"next\",\"refreshToken\":\"next-refresh\"}",MediaType.APPLICATION_JSON));
        assertEquals("next",client.refresh(credentials).token());server.verify();
    }
    @Test void rejectedRefreshIsAnAuthenticationFailureRatherThanBadGateway() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/identity/refresh"))
            .andRespond(withBadRequest().body("private provider response"));
        var error=assertThrows(com.hotrecharge.app.exception.ApiException.class,()->client.refresh(credentials));
        assertEquals(401,error.status);assertEquals("PROVIDER_AUTH",error.code);server.verify();
    }
    @Test void emailLoginDoesNotInventAMobileNumber() {
        String token="header."+Base64.getUrlEncoder().withoutPadding().encodeToString("{\"AccountId\":\"123\"}".getBytes(StandardCharsets.UTF_8))+".signature";
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/identity/login"))
            .andExpect(content().json("{\"AccessCode\":\"member@example.invalid\",\"Password\":\"p\"}"))
            .andRespond(withSuccess("{\"token\":\""+token+"\",\"refreshToken\":\"r\"}",MediaType.APPLICATION_JSON));
        var user=client.login("member@example.invalid","p").user();
        assertEquals("",user.mobile());assertEquals("member@example.invalid",user.email());server.verify();
    }
    @Test void documentedPascalCaseBalancesAreMappedWithoutLosingPrecision() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/account/balance/0"))
            .andExpect(header("Authorization","Bearer provider-secret"))
            .andRespond(withSuccess("[{\"AccountTypeId\":3,\"Name\":\"USD\",\"Balance\":12.34}]",MediaType.APPLICATION_JSON));
        var balance=client.balances(credentials).getFirst();
        assertEquals("12.34",balance.balance());assertEquals("USD",balance.currency());server.verify();
    }
    @Test void invalidLoginReturnsSafeCredentialError() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/identity/login"))
            .andRespond(withBadRequest().body("provider private error"));
        var error=assertThrows(com.hotrecharge.app.exception.ApiException.class,()->client.login("member@example.invalid","bad"));
        assertEquals(401,error.status);assertFalse(error.getMessage().contains("private"));server.verify();
    }
    @Test void balanceRequestUsesExplicitDefaultAndSwaggerEnvelopeForAllFourAccounts() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/account/balance/0"))
            .andExpect(method(HttpMethod.GET)).andExpect(header("Authorization","Bearer provider-secret"))
            .andRespond(withSuccess("""
                {"balances":[
                  {"accountTypeId":1,"name":"ZWG","balance":0},
                  {"accountTypeId":2,"name":"ZWG Non-VAT","balance":1.25},
                  {"accountTypeId":3,"name":"USD","balance":12.34},
                  {"accountTypeId":4,"name":"USD Non-VAT","balance":0.50}
                ]}
                """,MediaType.APPLICATION_JSON));
        var balances=client.balances(credentials);
        assertEquals(4,balances.size());assertEquals("0",balances.getFirst().balance());
        assertEquals("ZWG",balances.get(1).currency());assertEquals("USD",balances.get(2).currency());
        assertEquals("12.34",balances.get(2).balance());server.verify();
    }
    @Test void providerFailureLogsStatusAndTemplateWithoutResponseBodyOrPathArguments() {
        var logger=(ch.qos.logback.classic.Logger)org.slf4j.LoggerFactory.getLogger(LiveHotV3Client.class);
        var logs=new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        logs.start();logger.addAppender(logs);
        try {
            server.expect(requestTo("https://ssl.hot.co.zw/api/v3/query/transaction/private-reference"))
                .andRespond(withBadRequest().body("private-provider-body"));
            assertThrows(RuntimeException.class,()->client.lookup(credentials,"private-reference"));
            var event=logs.list.getLast();String fields=event.getKeyValuePairs().toString();
            assertTrue(fields.contains("/query/transaction/{reference}"));assertTrue(fields.contains("400"));
            assertFalse(fields.contains("private-"));assertFalse(fields.contains("provider-secret"));
            assertNull(event.getThrowableProxy());server.verify();
        } finally {logger.detachAppender(logs);logs.stop();}
    }
    @Test void catalogueStockBalancesAndLookupUseBearerHeaderAndDocumentedRoutes() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/products/0")).andExpect(header("Authorization","Bearer provider-secret"))
            .andRespond(withSuccess("{\"products\":[]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/query/stock/16"))
            .andRespond(withSuccess("{\"stock\":[{\"productId\":16,\"productCode\":\"D1\",\"name\":\"Fixture\",\"description\":\"Fixture only\",\"value\":1.00,\"currency\":\"USD\",\"walletTypeId\":3}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/account/balance/0"))
            .andRespond(withSuccess("[{\"accountTypeId\":4,\"name\":\"Utilities\",\"balance\":40}]",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/query/transaction/original-ref"))
            .andRespond(withSuccess("{\"rawData\":\"unverified\"}",MediaType.APPLICATION_JSON));
        assertTrue(client.products(credentials).isEmpty());assertEquals("D1",client.stock(credentials,"16").getFirst().productCode());
        assertEquals("4",client.balances(credentials).getFirst().id());assertEquals(PurchaseState.UNKNOWN,client.lookup(credentials,"original-ref").state());server.verify();
    }
    @Test void documentedEconetAirtimeAndBundleMetadataMapToDistinctCategories() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/products/0")).andRespond(withSuccess("""
            {"products":[
              {"productId":101,"name":"Econet USD Airtime","accountTypeId":3,"requiredOptions":[],"metaData":{"MinimumRecharge":"0.10","MaxRecharge":"300","RechargeAmountIncrement":"0.01","Currency":"USD","Network":"Econet","RechargeType":"Pinless","RechargeTypeInformation":"Airtime"}},
              {"productId":111,"name":"Econet USD Data&Bundles","accountTypeId":3,"RequiredOptions":[{"Name":"ProductCode","ParameterTypeId":"string"}],"metaData":{"Currency":"USD","Network":"Econet","RechargeType":"Pinless","RechargeTypeInformation":"Airtime"}},
              {"productId":999,"name":"Econet Airtime Legacy","accountTypeId":3,"requiredOptions":[],"metaData":{"Currency":"USD","Network":"Econet","RechargeType":"Pinless","RechargeTypeInformation":"Airtime"}}
            ]}
            """,MediaType.APPLICATION_JSON));
        var products=client.products(credentials);
        assertEquals(2,products.size());
        assertEquals("airtime",products.get(0).category());assertEquals("econet",products.get(0).network());
        assertEquals("bundle",products.get(1).category());assertEquals("ProductCode",products.get(1).requiredOptions().getFirst());
        assertEquals("",products.get(1).minAmount());server.verify();
    }
    @Test void invalidBusinessSchemaAndProviderErrorsCannotBecomeSuccess() {
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/account/balance/0"))
            .andRespond(withSuccess("{\"successful\":false}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ssl.hot.co.zw/api/v3/products/0")).andRespond(withUnauthorizedRequest().body("sensitive provider message"));
        assertThrows(RuntimeException.class,()->client.balances(credentials));
        var error=assertThrows(RuntimeException.class,()->client.products(credentials));assertFalse(error.getMessage().contains("sensitive"));server.verify();
    }
}
