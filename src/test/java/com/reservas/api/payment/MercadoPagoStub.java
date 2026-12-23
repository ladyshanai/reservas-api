package com.reservas.api.payment;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A tiny Mercado Pago for the tests: create, read, cancel and refund orders over real HTTP, with the rules of its
 * documentation (only an order nobody paid can be cancelled, and only a paid one refunded, once). A test decides what the customer did with
 * {@link #customer}.
 */
final class MercadoPagoStub implements AutoCloseable {

    static final String TOKEN = "TEST-token";
    private static final Pattern ORDER = Pattern.compile("/v1/orders/([^/]+)(/cancel|/refund)?");

    private final HttpServer server;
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
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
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
            } else if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                answer(exchange, 401, "{}");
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

    private void create(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String id = "ORD" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        Order order = new Order(id, JsonPath.read(body, "$.external_reference"), body);
        order.amount = JsonPath.read(body, "$.total_amount");
        orders.put(id, order);
        created.add(id);
        answer(exchange, 201, order.json());
    }

    private void existing(HttpExchange exchange) throws IOException {
        Matcher path = ORDER.matcher(exchange.getRequestURI().getPath());
        Order order = path.matches() ? orders.get(path.group(1)) : null;
        if (order == null) {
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
    }

    private static final class Order {
        private final String id;
        private final String reference;
        private final String request;
        private volatile String amount;
        private volatile String status = "created";

        private Order(String id, String reference, String request) {
            this.id = id;
            this.reference = reference;
            this.request = request;
        }

        private String json() {
            return """
                    {"id":"%s","type":"online","status":"%s","external_reference":"%s","total_amount":"%s",
                     "currency":"ARS","country_code":"ARG",
                     "checkout_url":"https://www.mercadopago.com.ar/checkout/v1/redirect?order_id=%s"}
                    """.formatted(id, status, reference, amount, id);
        }
    }
}
