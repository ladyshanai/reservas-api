package com.reservas.api.transfers;

import static com.reservas.api.support.AuthHelper.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.TestData;
import com.reservas.api.support.TestImages;

/** Parcel life cycle: request, photos, quote, answer, pick up and delivery, plus access rules. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ParcelFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    ParcelFlowTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private Long companyId;
    private Slot slot;
    private AuthenticatedUser customer;
    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        customer = data.customer(companyId);
        admin = data.admin(companyId);
    }

    @Test
    void fullLifeCycleFromRequestToDelivery() throws Exception {
        Long parcelId = idOf(request(customer, parcelBody(slot.getId(), false, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.senderPhone").value("2475408616"))
                .andExpect(jsonPath("$.quotedPrice").doesNotExist()));
        Long photoId = idOf(upload(customer, parcelId, TestImages.png()).andExpect(status().isCreated()));

        mvc.perform(get("/api/v1/admin/parcels").param("status", "REQUESTED").with(as(admin)))
                .andExpect(jsonPath("$[0].parcel.id").value(parcelId))
                .andExpect(jsonPath("$[0].parcel.photoIds[0]").value(photoId))
                .andExpect(jsonPath("$[0].customer.name").exists());
        quote(admin, parcelId, "8000.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.parcel.status").value("QUOTED"));
        quote(admin, parcelId, "7500.00").andExpect(jsonPath("$.parcel.quotedPrice").value(7500.00));

        customerStatus(customer, parcelId, "CONFIRMED").andExpect(jsonPath("$.status").value("CONFIRMED"));
        adminStatus(parcelId, "PICKED_UP").andExpect(jsonPath("$.parcel.status").value("PICKED_UP"));
        customerStatus(customer, parcelId, "CANCELLED").andExpect(status().isUnprocessableContent());
        adminStatus(parcelId, "COMPLETED").andExpect(jsonPath("$.parcel.status").value("COMPLETED"));

        mvc.perform(get("/api/v1/offerings/{id}/slots", slot.getOffering().getId()).with(as(customer)))
                .andExpect(jsonPath("$[0].freeSeats").value(4)); // parcels never take seats
    }

    @Test
    void invalidStepsAreRejected() throws Exception {
        Long parcelId = idOf(request(customer, parcelBody(slot.getId(), false, null)));

        customerStatus(customer, parcelId, "CONFIRMED")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se puede aceptar una cotización pendiente."));
        adminStatus(parcelId, "COMPLETED").andExpect(status().isUnprocessableContent());
        customerStatus(customer, parcelId, "PICKED_UP").andExpect(status().isUnprocessableContent());

        quote(admin, parcelId, "5000").andExpect(status().isOk());
        upload(customer, parcelId, TestImages.png())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se pueden agregar fotos mientras la solicitud está pendiente."));

        customerStatus(customer, parcelId, "REJECTED").andExpect(jsonPath("$.status").value("REJECTED"));
        quote(admin, parcelId, "6000").andExpect(status().isUnprocessableContent());
    }

    @Test
    void aCashEnvelopeMustDeclareItsAmount() throws Exception {
        request(customer, parcelBody(slot.getId(), true, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Un sobre con dinero debe indicar el monto declarado."));
        request(customer, parcelBody(slot.getId(), false, "1000"))
                .andExpect(status().isUnprocessableContent());
        request(customer, parcelBody(slot.getId(), true, "150000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.declaredAmount").value(150000.00));
    }

    @Test
    void aDepartedSlotDoesNotTakeParcels() throws Exception {
        Slot yesterday = data.slot(companyId, slot.getOffering(), LocalDate.now(clock).minusDays(1), 4);

        request(customer, parcelBody(yesterday.getId(), false, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida ya partió."));
    }

    @Test
    void fakeImagesAreRejectedAndTheLimitIsFive() throws Exception {
        Long parcelId = idOf(request(customer, parcelBody(slot.getId(), false, null)));
        byte[] exe = "MZ this program cannot be run in DOS mode".getBytes(StandardCharsets.ISO_8859_1);

        mvc.perform(multipart("/api/v1/parcels/{id}/photos", parcelId)
                        .file(new MockMultipartFile("photo", "foto.jpg", "image/jpeg", exe))
                        .with(as(customer)).with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se aceptan fotos JPG o PNG."));

        for (int i = 0; i < 5; i++) {
            upload(customer, parcelId, TestImages.png()).andExpect(status().isCreated());
        }
        upload(customer, parcelId, TestImages.png())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se pueden subir hasta 5 fotos por paquete."));
    }

    @Test
    void storedPhotosHaveNoLocationData() throws Exception {
        Long parcelId = idOf(request(customer, parcelBody(slot.getId(), false, null)));
        Long photoId = idOf(upload(customer, parcelId, TestImages.jpegWithMetadata()));

        byte[] stored = mvc.perform(get("/api/v1/parcels/{p}/photos/{f}", parcelId, photoId).with(as(customer)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(TestImages.GPS_MARKER);
    }

    @Test
    void onlyTheOwnerAndTheAdminSeeAParcelAndItsPhotos() throws Exception {
        Long parcelId = idOf(request(customer, parcelBody(slot.getId(), false, null)));
        Long photoId = idOf(upload(customer, parcelId, TestImages.png()));
        AuthenticatedUser otherCustomer = data.customer(companyId);
        Long otherCompany = data.newCompany();
        AuthenticatedUser outsider = data.customer(otherCompany);
        AuthenticatedUser otherAdmin = data.admin(otherCompany);

        mvc.perform(get("/api/v1/parcels/{p}/photos/{f}", parcelId, photoId).with(as(admin)))
                .andExpect(status().isOk());
        for (AuthenticatedUser intruder : new AuthenticatedUser[] {otherCustomer, outsider, otherAdmin}) {
            mvc.perform(get("/api/v1/parcels/{p}/photos/{f}", parcelId, photoId).with(as(intruder)))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/parcels/{p}", parcelId).with(as(intruder)))
                    .andExpect(status().isNotFound());
            upload(intruder, parcelId, TestImages.png()).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/v1/admin/parcels/{p}", parcelId).with(as(otherAdmin)))
                .andExpect(status().isNotFound());
        quote(customer, parcelId, "1000").andExpect(status().isForbidden());
    }

    @Test
    void invalidDataIsRejectedPerField() throws Exception {
        request(customer, "{\"cashEnvelope\":false,\"senderPhone\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slotId").exists())
                .andExpect(jsonPath("$.errors.type").exists())
                .andExpect(jsonPath("$.errors.senderPhone").value("El teléfono no es válido"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions request(AuthenticatedUser user, String body) throws Exception {
        return mvc.perform(post("/api/v1/parcels").with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions upload(AuthenticatedUser user, Long parcelId, byte[] image) throws Exception {
        return mvc.perform(multipart("/api/v1/parcels/{id}/photos", parcelId)
                .file(new MockMultipartFile("photo", "foto", "application/octet-stream", image))
                .with(as(user)).with(csrf()));
    }

    private ResultActions quote(AuthenticatedUser user, Long parcelId, String price) throws Exception {
        return mvc.perform(put("/api/v1/admin/parcels/{id}/quote", parcelId).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":" + price + "}"));
    }

    private ResultActions customerStatus(AuthenticatedUser user, Long parcelId, String status) throws Exception {
        return mvc.perform(patch("/api/v1/parcels/{id}", parcelId).with(as(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private ResultActions adminStatus(Long parcelId, String status) throws Exception {
        return mvc.perform(patch("/api/v1/admin/parcels/{id}", parcelId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private static String parcelBody(Long slotId, boolean cashEnvelope, String declaredAmount) {
        return """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA","description":"Caja con repuestos",
                 "size":"SMALL","cashEnvelope":%s,"declaredAmount":%s,
                 "senderName":"Ana","senderPhone":"2475 40-8616",
                 "recipientName":"Luis","recipientPhone":"11 5555-0000"}
                """.formatted(slotId, cashEnvelope, declaredAmount);
    }

    private static Long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
}
