package com.reservas.api.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.common.web.IdempotencyKey;

/**
 * A customer without an account using the public API of one company.
 * Each request comes from a different IP unless one is fixed, so the daily limit per IP
 * only shows up in the tests about it.
 */
public final class PublicClient {

    public static final String NAME = "Ana Pérez";

    private final MockMvc mvc;
    private final String slug;
    private final String ip;

    private PublicClient(MockMvc mvc, String slug, String ip) {
        this.mvc = mvc;
        this.slug = slug;
        this.ip = ip;
    }

    public static PublicClient of(MockMvc mvc, String slug) {
        return new PublicClient(mvc, slug, null);
    }

    /** Same client, always from this IP. */
    public PublicClient fromIp(String fixedIp) {
        return new PublicClient(mvc, slug, fixedIp);
    }

    public String url(String path) {
        return "/api/v1/public/companies/" + slug + path;
    }

    /** GET of a public resource, e.g. read("/offerings/{id}/slots", id). */
    public ResultActions read(String path, Object... variables) throws Exception {
        return mvc.perform(get(url(path), variables).with(clientAddress()));
    }

    /** POST of JSON to a public resource, with the CSRF token as the frontend sends it. */
    public ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post(url(path)).with(clientAddress()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Same, with the identifier the frontend gives to each booking request. */
    public ResultActions send(String path, String json, String requestId) throws Exception {
        return mvc.perform(post(url(path)).with(clientAddress()).with(csrf()).header(IdempotencyKey.HEADER, requestId)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    public ResultActions lookUp(String code, String phone) throws Exception {
        return send("/booking-lookups", """
                {"code":"%s","phone":"%s"}""".formatted(code, phone));
    }

    public ResultActions changeStatus(String code, String phone, String status) throws Exception {
        return mvc.perform(patch(url("/bookings/{code}"), code).with(clientAddress()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"phone":"%s","status":"%s"}""".formatted(phone, status)));
    }

    public ResultActions startCheckout(String code, String phone) throws Exception {
        return send("/bookings/" + code + "/checkouts", """
                {"phone":"%s"}""".formatted(phone));
    }

    public ResultActions confirmPayment(String code) throws Exception {
        return mvc.perform(post(url("/bookings/{code}/payment-confirmations"), code).with(clientAddress()).with(csrf()));
    }

    /** Pays a booking the way the web does: checkout, then confirmation when the customer comes back. */
    public ResultActions pay(String code, String phone) throws Exception {
        startCheckout(code, phone).andExpect(status().isCreated());
        return confirmPayment(code).andExpect(status().isOk());
    }

    /** Uploads one parcel photo, proving ownership with the booking code and phone. */
    public ResultActions uploadPhoto(String code, String phone, MockMultipartFile photo) throws Exception {
        return mvc.perform(multipart(url("/parcels/{code}/photos"), code).file(photo).param("phone", phone)
                .with(clientAddress()).with(csrf()));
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

    /** Every request comes from this client's IP, or from a random one so tests do not share the IP limit. */
    private RequestPostProcessor clientAddress() {
        String address = ip != null ? ip : "10.0." + ThreadLocalRandom.current().nextInt(256) + "."
                + ThreadLocalRandom.current().nextInt(256);
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
