package com.reservas.api.payment;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A tiny Mercado Pago for the tests: create, read, cancel and refund orders over real HTTP, with the rules of its
 * documentation (only an order nobody paid can be cancelled, and only a paid one refunded, once). Each order belongs to
 * the account whose token created it, and no other account finds it. Accounts are connected with OAuth, and a refresh
 * token works once. A test decides what the customer did with {@link #customer}.
 */
final class MercadoPagoStub implements AutoCloseable {

    static final String CLIENT_ID = "app-1";
    static final String CLIENT_SECRET = "app-secret";
    private static final Pattern ORDER = Pattern.compile("/v1/orders/([^/]+)(/cancel|/refund)?");

    private final HttpServer server;
    /** The account of each good token. */
    private final Map<String, String> accessTokens = new ConcurrentHashMap<>();
    private final Map<String, String> refreshTokens = new ConcurrentHashMap<>();
    private final Map<String, Accepted> codes = new ConcurrentHashMap<>();
    private final AtomicInteger renewals = new AtomicInteger();
    private volatile String site = "MLA";
    private volatile CountDownLatch holdRenewals = new CountDownLatch(0);
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final List<String> created = new CopyOnWriteArrayList<>();
    private final AtomicInteger refunds = new AtomicInteger();
    private volatile boolean down;
    private volatile boolean withoutBalance;
    private volatile boolean slowRefunds;

    MercadoPagoStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/v1/orders", this::handle);
        server.createContext("/oauth/token", this::token);
        server.createContext("/users/me", this::owner);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** The owner of the account accepts on the page of Mercado Pago. Returns the code that comes back. */
    String accept(String account, String challenge) {
        String code = "TG-" + UUID.randomUUID();
        codes.put(code, new Accepted(account, challenge));
        return code;
    }

    /** New good tokens for an account, as if it had been connected. */
    Tokens tokensOf(String account) {
        Tokens tokens = new Tokens("APP_USR-" + UUID.randomUUID(), "TG-R-" + UUID.randomUUID());
        accessTokens.put(tokens.access(), account);
        refreshTokens.put(tokens.refresh(), account);
        return tokens;
    }

    /** Its owner takes the permissions back. */
    void revoke(String account) {
        accessTokens.values().removeIf(account::equals);
        refreshTokens.values().removeIf(account::equals);
    }

    /** Only the access token stops working. */
    void expireAccess(String account) {
        accessTokens.values().removeIf(account::equals);
    }

    int renewals() {
        return renewals.get();
    }

    void setSite(String newSite) {
        this.site = newSite;
    }

    /** Renewals wait until the test counts it down. */
    CountDownLatch holdRenewals() {
        holdRenewals = new CountDownLatch(1);
        return holdRenewals;
    }

    String accountOf(String orderId) {
        return orders.get(orderId).account;
    }

    /** What happened to the order of a booking: "processed", "processing", "failed"... */
    void customer(String bookingCode, String status) {
        orders.get(orderOf(bookingCode)).status = status;
    }

    void amount(String bookingCode, String amount) {
        orders.get(orderOf(bookingCode)).amount = amount;
    }

    String statusOf(String orderId) {
        return orders.get(orderId).status;
    }

    /** Last order created for a booking. */
    String orderOf(String bookingCode) {
        return ordersOf(bookingCode).getLast();
    }

    List<String> ordersOf(String bookingCode) {
        return created.stream().filter(id -> orders.get(id).reference.equals(bookingCode)).toList();
    }

    String requestOf(String bookingCode) {
        return orders.get(orderOf(bookingCode)).request;
    }

    void setDown(boolean isDown) {
        this.down = isDown;
    }

    /** How many refunds it made, so a test can tell that nobody got the money back twice. */
    int refunds() {
        return refunds.get();
    }

    void setWithoutBalance(boolean isWithoutBalance) {
        this.withoutBalance = isWithoutBalance;
    }

    /** Accepts the refund, but the order is still "processed" for a while. */
    void setSlowRefunds(boolean isSlow) {
        this.slowRefunds = isSlow;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (down) {
                answer(exchange, 500, "{\"errors\":[{\"code\":\"internal_error\",\"message\":\"Falló para ana@example.com\"}]}");
            } else if (accountIn(exchange) == null) {
                answer(exchange, 401, "{\"errors\":[{\"code\":\"invalid_credentials\"}]}");
            } else if (exchange.getRequestMethod().equals("POST")
                    && exchange.getRequestHeaders().getFirst("X-Idempotency-Key") == null) {
                answer(exchange, 400, "{}");
            } else if (exchange.getRequestURI().getPath().equals("/v1/orders")) {
                create(exchange);
            } else {
                existing(exchange);
            }
        }
    }

    private String accountIn(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        return header == null ? null : accessTokens.get(header.replace("Bearer ", ""));
    }

    private void token(HttpExchange exchange) throws IOException {
        try (exchange) {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> request = JsonPath.read(body, "$");
            if (down) {
                answer(exchange, 500, "{}");
            } else if (!CLIENT_ID.equals(request.get("client_id"))
                    || !CLIENT_SECRET.equals(request.get("client_secret"))) {
                answer(exchange, 400, "{\"error\":\"invalid_client\"}");
            } else {
                String account = request.get("grant_type").equals("refresh_token")
                        ? renewed((String) request.get("refresh_token"))
                        : accepted(request);
                if (account == null) {
                    answer(exchange, 400, "{\"message\":\"no\",\"error\":\"invalid_grant\",\"status\":400}");
                } else {
                    Tokens tokens = tokensOf(account);
                    answer(exchange, 200, """
                            {"access_token":"%s","token_type":"bearer","expires_in":15552000,"scope":"offline_access",
                             "user_id":%s,"refresh_token":"%s","public_key":"x","live_mode":true}
                            """.formatted(tokens.access(), account, tokens.refresh()));
                }
            }
        }
    }

    private String renewed(String refreshToken) {
        renewals.incrementAndGet();
        try {
            holdRenewals.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return refreshTokens.remove(refreshToken);
    }

    private String accepted(Map<String, Object> request) {
        Accepted accepted = codes.remove((String) request.get("code"));
        String redirect = (String) request.get("redirect_uri");
        return accepted != null && redirect.endsWith("/api/v1/public/payment-account-callback")
                && challengeOf((String) request.get("code_verifier")).equals(accepted.challenge)
                ? accepted.account : null;
    }

    private static String challengeOf(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void owner(HttpExchange exchange) throws IOException {
        try (exchange) {
            String account = accountIn(exchange);
            answer(exchange, account == null ? 401 : 200,
                    "{\"id\":%s,\"nickname\":\"CUENTA%s\",\"site_id\":\"%s\"}".formatted(account, account, site));
        }
    }

    private void create(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String id = "ORD" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        Order order = new Order(id, accountIn(exchange), JsonPath.read(body, "$.external_reference"), body);
        order.amount = JsonPath.read(body, "$.total_amount");
        orders.put(id, order);
        created.add(id);
        answer(exchange, 201, order.json());
    }

    private void existing(HttpExchange exchange) throws IOException {
        Matcher path = ORDER.matcher(exchange.getRequestURI().getPath());
        Order order = path.matches() ? orders.get(path.group(1)) : null;
        if (order == null || !order.account.equals(accountIn(exchange))) {
            answer(exchange, 404, "{}");
        } else if (path.group(2) == null) {
            answer(exchange, 200, order.json());
        } else if (path.group(2).equals("/refund")) {
            refund(exchange, order);
        } else if (order.status.equals("created")) {
            order.status = "canceled";
            answer(exchange, 200, order.json());
        } else {
            answer(exchange, 409, "{}");
        }
    }

    private void refund(HttpExchange exchange, Order order) throws IOException {
        synchronized (order) {
            if (withoutBalance || !order.status.equals("processed")) {
                answer(exchange, 409, "{}");
                return;
            }
            refunds.incrementAndGet();
            if (!slowRefunds) {
                order.status = "refunded";
            }
        }
        answer(exchange, 201, order.json());
    }

    private static void answer(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    @Override
    public void close() {
        server.stop(0);
        ((ExecutorService) server.getExecutor()).shutdownNow();
    }

    record Tokens(String access, String refresh) {
    }

    private record Accepted(String account, String challenge) {
    }

    private static final class Order {
        private final String id;
        private final String account;
        private final String reference;
        private final String request;
        private volatile String amount;
        private volatile String status = "created";

        private Order(String id, String account, String reference, String request) {
            this.id = id;
            this.account = account;
            this.reference = reference;
            this.request = request;
        }

        private String json() {
            return """
                    {"id":"%s","type":"online","status":"%s","external_reference":"%s","total_amount":"%s",
                     "currency":"ARS","country_code":"ARG","user_id":"%s",
                     "checkout_url":"https://www.mercadopago.com.ar/checkout/v1/redirect?order_id=%s"}
                    """.formatted(id, status, reference, amount, account, id);
        }
    }
}
