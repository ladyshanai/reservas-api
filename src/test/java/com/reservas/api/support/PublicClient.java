package com.reservas.api.support;

import static com.reservas.api.support.AuthHelper.as;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.RetrySecret;

import jakarta.servlet.http.Cookie;

/**
 * The browser of a customer without an account using the public API of one company. It keeps the cookie with its
 * private key, as a real one does.
 * Each request comes from a different IP unless one is fixed, so the daily limit per IP
 * only shows up in the tests about it.
 */
public final class PublicClient {

    public static final String NAME = "Ana Pérez";

    private final MockMvc mvc;
    private final String slug;
    private final String ip;
    private final String host;

    /** Cookie with the private key of this browser, once it has one. */
    private final AtomicReference<Cookie> cookie;

    private PublicClient(MockMvc mvc, String slug, String ip, String host,
                         AtomicReference<Cookie> cookie) {
        this.mvc = mvc;
        this.slug = slug;
        this.ip = ip;
        this.host = host;
        this.cookie = cookie;
    }

    /** A browser that has never been here. */
    public static PublicClient of(MockMvc mvc, String slug) {
        return new PublicClient(mvc, slug, null, "localhost", new AtomicReference<>());
    }

    /** The same browser, always from this IP. */
    public PublicClient fromIp(String fixedIp) {
        return new PublicClient(mvc, slug, fixedIp, host, cookie);
    }

    /** The same browser, on another address of the web. */
    public PublicClient at(String otherHost) {
        return new PublicClient(mvc, slug, ip, otherHost, cookie);
    }

    public String url(String path) {
        return "/api/v1/public/companies/" + slug + path;
    }

    /** GET of a public resource, e.g. read("/offerings/{id}/slots", id). */
    public ResultActions read(String path, Object... variables) throws Exception {
        return perform(get(url(path), variables));
    }

    /** POST of JSON to a public resource, with the CSRF token as the frontend sends it. */
    public ResultActions send(String path, String json) throws Exception {
        return perform(post(url(path)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Same, with the identifier the frontend gives to each booking request. */
    public ResultActions send(String path, String json, String requestId) throws Exception {
        return perform(post(url(path)).with(csrf()).header(IdempotencyKey.HEADER, requestId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Same, with the secret that proves a repeated request is from the same customer. */
    public ResultActions send(String path, String json, String requestId, String retrySecret) throws Exception {
        return perform(post(url(path)).with(csrf()).header(IdempotencyKey.HEADER, requestId)
                .header(RetrySecret.HEADER, retrySecret).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** What anyone with the code sees. */
    public ResultActions lookUp(String code) throws Exception {
        return send("/booking-lookups", """
                {"code":"%s"}""".formatted(code));
    }

    /** The whole booking, if this browser may manage it. */
    public ResultActions open(String code) throws Exception {
        return read("/bookings/{code}", code);
    }

    public ResultActions changeStatus(String code, String status) throws Exception {
        return perform(patch(url("/bookings/{code}"), code).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status":"%s"}""".formatted(status)));
    }

    public ResultActions startCheckout(String code) throws Exception {
        return send("/bookings/" + code + "/checkouts", "{}");
    }

    public ResultActions confirmPayment(String code) throws Exception {
        return perform(post(url("/bookings/{code}/payment-confirmations"), code).with(csrf()));
    }

    /** Pays a booking the way the web does: checkout, then confirmation when the customer comes back. */
    public ResultActions pay(String code) throws Exception {
        startCheckout(code).andExpect(status().isCreated());
        return confirmPayment(code).andExpect(status().isOk());
    }

    public ResultActions uploadPhoto(String code, MockMultipartFile photo) throws Exception {
        return perform(multipart(url("/parcels/{code}/photos"), code).file(photo).with(csrf()));
    }

    /** "Usar en otro dispositivo". */
    public ResultActions askAccessCode(String code) throws Exception {
        return send("/bookings/" + code + "/access-codes", "");
    }

    public ResultActions redeem(String code, String accessCode) throws Exception {
        return send("/bookings/" + code + "/accesses", """
                {"accessCode":"%s"}""".formatted(accessCode));
    }

    /** "Olvidar en este dispositivo". */
    public ResultActions forget(String code) throws Exception {
        return perform(delete(url("/bookings/{code}/accesses/current"), code).with(csrf()));
    }

    /** The company dictates an access code for a booking this browser did not make, and the customer types it. */
    public void getAccessFrom(AuthenticatedUser admin, Long bookingId, String code) throws Exception {
        String issued = mvc.perform(post("/api/v1/admin/bookings/{id}/access-codes", bookingId).with(as(admin))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"revokePrevious\":false}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        redeem(code, JsonPath.read(issued, "$.accessCode")).andExpect(status().isNoContent());
    }

    /** The private key this browser holds, or null. */
    public String browserKey() {
        Cookie held = cookie.get();
        return held == null ? null : held.getValue();
    }

    /** Makes this browser send that key, as someone who forged or copied a cookie would. */
    public PublicClient holding(String browserKey) {
        cookie.set(new Cookie("booking_access_" + slug, browserKey));
        return this;
    }

    /** JSON fragment with the customer's contact data, to put inside a booking request. */
    public static String customer(String phone) {
        return """
                "customer":{"name":"%s","phone":"%s"}""".formatted(NAME, phone);
    }

    /** A valid phone that no other test uses. */
    public static String newPhone() {
        return "11" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    public static String codeOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.booking.code");
    }

    public static Long longAt(ResultActions result, String path) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), path)).longValue();
    }

    private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        Cookie held = cookie.get();
        ResultActions result = mvc.perform(
                held == null ? request.with(clientAddress()) : request.with(clientAddress()).cookie(held));
        Cookie received = result.andReturn().getResponse().getCookie("booking_access_" + slug);
        if (received != null) {
            cookie.set(new Cookie(received.getName(), received.getValue()));
        }
        return result;
    }

    /** Every request comes from this client's IP, or from a random one so tests do not share the IP limit. */
    private RequestPostProcessor clientAddress() {
        String address = ip != null ? ip : "10.0." + ThreadLocalRandom.current().nextInt(256) + "."
                + ThreadLocalRandom.current().nextInt(256);
        return request -> {
            request.setRemoteAddr(address);
            request.setServerName(host);
            return request;
        };
    }
}
