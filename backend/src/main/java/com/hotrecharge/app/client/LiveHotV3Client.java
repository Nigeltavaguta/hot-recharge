package com.hotrecharge.app.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotrecharge.app.config.HotConfig;
import com.hotrecharge.app.dto.Contracts.*;
import com.hotrecharge.app.exception.ApiException;
import com.hotrecharge.app.model.PurchaseState;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import java.net.http.HttpClient;
import java.time.*;
import java.util.*;

/** Documented transport surface. Unknown provider structures fail closed, never guessed. */
@Component @ConditionalOnProperty(name="hot.mode",havingValue="live")
public class LiveHotV3Client implements HotV3Client {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(LiveHotV3Client.class);
    private void transportLog(String method,String route,long started,int status,String outcome) {
        LOG.atLevel(status>=400?org.slf4j.event.Level.WARN:org.slf4j.event.Level.INFO)
            .addKeyValue("event","provider_request_completed").addKeyValue("provider","hot_v3")
            .addKeyValue("method",method).addKeyValue("route",route).addKeyValue("upstreamStatus",status)
            .addKeyValue("outcome",outcome).addKeyValue("durationMs",(System.nanoTime()-started)/1_000_000)
            .log("HOT provider request completed");
    }
    private final RestClient http; private final ObjectMapper mapper;
    private boolean purchaseEnabled;
    @org.springframework.beans.factory.annotation.Autowired
    public LiveHotV3Client(HotConfig config,ObjectMapper mapper) {
        this.mapper=mapper;
        purchaseEnabled=config.transactionsEnabled;
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofMillis(config.connectTimeout)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory=new JdkClientHttpRequestFactory(client);factory.setReadTimeout(Duration.ofMillis(config.readTimeout));
        http=RestClient.builder().baseUrl(config.baseUrl).requestFactory(factory).defaultHeader("Accept","application/json").build();
    }
    LiveHotV3Client(RestClient http,ObjectMapper mapper) {this.http=http;this.mapper=mapper;}
    private JsonNode post(String path,Object body,Credentials c) {
        long started=System.nanoTime();
        try { var req=http.post().uri(path).contentType(org.springframework.http.MediaType.APPLICATION_JSON);
            if(c!=null) req.header("Authorization","Bearer "+c.token());
            var result=req.body(body).retrieve().toEntity(JsonNode.class);
            transportLog("POST",path,started,result.getStatusCode().value(),"response_received");return result.getBody();
        } catch(RestClientResponseException e) {
            transportLog("POST",path,started,e.getStatusCode().value(),"http_error");
            if(path.equals("/identity/login") && (e.getStatusCode().value()==400 || e.getStatusCode().value()==401))
                throw new ApiException(401,"BAD_CREDENTIALS","Email/mobile number or password is incorrect.");
            if(path.equals("/identity/refresh") && (e.getStatusCode().value()==400 || e.getStatusCode().value()==401))
                throw new ApiException(401,"PROVIDER_AUTH","Your HOT Recharge session has expired. Sign in again.");
            throw safe(e.getStatusCode().value());
        }
        catch(RestClientException e) { transportLog("POST",path,started,503,"transport_or_decode_error");throw new ApiException(503,"PROVIDER_UNAVAILABLE","Provider response unavailable; verify any submitted purchase."); }
    }
    private JsonNode get(String path,Credentials c,Object... args) {
        long started=System.nanoTime();
        try { var result=http.get().uri(path,args).header("Authorization","Bearer "+c.token()).retrieve().toEntity(JsonNode.class);
            transportLog("GET",path,started,result.getStatusCode().value(),"response_received");return result.getBody(); }
        catch(RestClientResponseException e) { transportLog("GET",path,started,e.getStatusCode().value(),"http_error");throw safe(e.getStatusCode().value()); }
        catch(RestClientException e) { transportLog("GET",path,started,503,"transport_or_decode_error");throw new ApiException(503,"PROVIDER_UNAVAILABLE","Provider query unavailable."); }
    }
    private ApiException safe(int status) { return new ApiException(status==401?401:502,status==401?"PROVIDER_AUTH":"PROVIDER_REJECTED",status==401?"Sign in again to reconnect your HOT account.":"Provider request could not be completed."); }
    private String required(JsonNode n,String name) {
        if(n==null || !n.hasNonNull(name) || n.get(name).asText().isBlank()) throw schema("required_field_missing",name); return n.get(name).asText();
    }
    private ApiException schema() { return schema("unexpected_shape","unspecified"); }
    private ApiException schema(String reason,String field) {
        LOG.atError().addKeyValue("event","provider_schema_mismatch").addKeyValue("reason",reason)
            .addKeyValue("field",field).log("HOT provider response mapping failed");
        return new ApiException(502,"UNVERIFIED_PROVIDER_SCHEMA","Provider response mapping requires verification.");
    }
    public Credentials login(String code,String password) {
        JsonNode n=post("/identity/login",new HotV3Dtos.LoginRequest(code,password),null);
        String token=required(n,"token");
        try {
            // Claims are read only from the token received over authenticated provider TLS, never device input.
            JsonNode claims=mapper.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
            String account=required(claims,"AccountId");
            return new Credentials(token,required(n,"refreshToken"),new User(account,"","",code.contains("@")?"":code,claims.path("email").asText(code.contains("@")?code:"")));
        } catch(ApiException e) { throw e; } catch(Exception e) { throw schema(); }
    }
    public Credentials refresh(Credentials c) {
        JsonNode n=post("/identity/refresh",new HotV3Dtos.RefreshRequest(c.token(),c.refreshToken()),null);
        if(n!=null && n.has("errors") && !n.hasNonNull("token"))
            throw new ApiException(401,"PROVIDER_AUTH","Your HOT Recharge session has expired. Sign in again.");
        return new Credentials(required(n,"token"),required(n,"refreshToken"),c.user());
    }
    public List<Balance> balances(Credentials c) {
        JsonNode n=get("/account/balance/0",c);
        // Envelope not confirmed. Accept only explicit array or balances array, never empty-on-error.
        JsonNode list=n!=null&&n.isArray()?n:n==null?null:n.get("balances");
        if(list==null||!list.isArray()) throw schema("expected_balance_array","balances");
        List<Balance> out=new ArrayList<>();
        for(JsonNode item:list) {
            String id=balanceField(item,"accountTypeId","AccountTypeId");String currency=switch(id){case "1","2"->"ZWG";case "3","4"->"USD";default->throw schema();};
            String balance=balanceField(item,"balance","Balance");
            try { new java.math.BigDecimal(balance); } catch(NumberFormatException e) { throw schema("invalid_decimal","balance"); }
            out.add(new Balance(id,balanceField(item,"name","Name"),balance,currency,Instant.now()));
        } return out;
    }
    private String balanceField(JsonNode item,String camel,String pascal) {
        return required(item,item.has(camel)?camel:pascal);
    }
    public List<Product> products(Credentials c) {
        JsonNode root=get("/products/0",c);if(root==null||!root.path("products").isArray())throw schema();
        List<Product> out=new ArrayList<>();
        for(JsonNode p:root.path("products")) {
            JsonNode m=p.path("metaData");String net=m.path("Network").asText("").toLowerCase(Locale.ROOT);
            String type=m.path("RechargeType").asText("").toLowerCase(Locale.ROOT);
            String info=m.path("RechargeTypeInformation").asText("").toLowerCase(Locale.ROOT);
            String name=p.path("name").asText("").toLowerCase(Locale.ROOT);
            String category=net.equals("zesa")||name.contains("zesa")?"zesa":
                type.contains("data")||type.contains("bundle")||info.contains("bundle")||p.path("requiredOptions").toString().contains("ProductCode")?"bundle":
                type.contains("airtime")||info.contains("airtime")||info.isBlank()&&Set.of("econet","netone","telecel").contains(net)?"airtime":
                "payment";
            List<String> options=new ArrayList<>();for(JsonNode o:p.path("requiredOptions")) options.add(required(o,"name"));
            String id=required(p,"productId");
            String currency=required(m,"Currency");
            String account=required(p,"accountTypeId");
            String min=m.path("MinimumRecharge").asText("");String max=m.path("MaxRecharge").asText("");String increment=m.path("RechargeAmountIncrement").asText("");
            if(category.equals("airtime")&&(min.isBlank()||max.isBlank()||increment.isBlank()))
                throw schema("airtime_limits_missing","metaData.MinimumRecharge/MaxRecharge/RechargeAmountIncrement");
            out.add(new Product(id,category,Set.of("econet","netone","telecel").contains(net)?net:null,required(p,"name"),currency,account,min,max,increment,options,m.has("AccountQuery")));
        } return out;
    }
    public List<Stock> stock(Credentials c,String id) {
        JsonNode n=get("/query/stock/{id}",c,id);if(n==null||!n.path("stock").isArray())throw schema();
        List<Stock> out=new ArrayList<>();for(JsonNode s:n.path("stock")) {
            String code=required(s,"productCode");String stockProductId=required(s,"productId");
            if(!id.equals(stockProductId))throw schema("stock_product_id_mismatch","productId");
            out.add(new Stock(id+":"+code,id,code,required(s,"name"),required(s,"description"),required(s,"value"),required(s,"currency"),required(s,"walletTypeId"),"",""));
        }return out;
    }
    public Map<String,String> customer(Credentials c,String id,String target) {
        JsonNode n=get("/query/customer/{id}/{target}",c,id,target);
        JsonNode details=n==null?null:n.has("details")?n.get("details"):n.get("Details");
        if(details==null||!details.isObject())throw schema();
        Map<String,String> out=new LinkedHashMap<>();details.fields().forEachRemaining(e->out.put(e.getKey(),e.getValue().asText("")));
        if(out.isEmpty())throw ApiException.invalid("Meter not found. Check the number.");
        return out;
    }
    public Result recharge(Credentials c,Recharge r) {
        if(!purchaseEnabled)throw new ApiException(503,"LIVE_PURCHASES_DISABLED","Real purchases are switched off on this server.");
        var options=r.options().entrySet().stream().map(e->new HotV3Dtos.RechargeOption(e.getKey(),"string",e.getValue())).toList();
        JsonNode n=post("/products/recharge",new HotV3Dtos.RechargeRequest(r.agentReference(),Integer.parseInt(r.productId()),r.target(),new java.math.BigDecimal(r.amount()),options),c);
        try {return new ProviderResultAdapter().fromRecharge(n);}
        catch(Exception e){return new Result(PurchaseState.UNKNOWN,null,null,null,null,"Unrecognized provider result; verify original reference.");}
    }
    public Result lookup(Credentials c,String reference) {
        return new ProviderResultAdapter().fromLookup(get("/query/transaction/{reference}",c,reference),mapper);
    }
    @Override public String pin(Credentials c,String rechargeId) {
        try {
            String body=http.post().uri("/pin/{id}",rechargeId).header("Authorization","Bearer "+c.token()).accept(org.springframework.http.MediaType.ALL).retrieve().body(String.class);
            return body==null?null:body.trim().replaceAll("^\"|\"$","");
        } catch(RestClientResponseException e) { throw safe(e.getStatusCode().value()); }
        catch(RestClientException e) { throw new ApiException(503,"PROVIDER_UNAVAILABLE","Provider PIN unavailable."); }
    }
    /** Exact documented request shape for later approved dispatch. No automatic retries. */
    public Map<String,Object> rechargePayload(Recharge r) {
        List<Map<String,String>> options=r.options().entrySet().stream().map(e->Map.of("Name",e.getKey(),"ParameterType","string","Value",e.getValue())).toList();
        return Map.of("AgentReference",r.agentReference(),"ProductId",Integer.parseInt(r.productId()),"Target",r.target(),"Amount",new java.math.BigDecimal(r.amount()),"RechargeOptions",options);
    }
}
